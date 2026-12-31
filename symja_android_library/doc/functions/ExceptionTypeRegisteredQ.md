## ExceptionTypeRegisteredQ

```
ExceptionTypeRegisteredQ(type)
ExceptionTypeRegisteredQ(type, tags)
```

> whether `type` is a registered exception type. No type is registered in Symja, so it gives `False`.

A second argument which is not a string, a symbol or a non-empty list of them prints `ExceptionTypeRegisteredQ::invpars`, and the call stays unevaluated.

### Examples

```
>> ExceptionTypeRegisteredQ("io")
False
```

### Related terms
[Exception](Exception.md), [ExceptionQ](ExceptionQ.md), [ExceptionTypes](ExceptionTypes.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ExceptionTypeRegisteredQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L414)
