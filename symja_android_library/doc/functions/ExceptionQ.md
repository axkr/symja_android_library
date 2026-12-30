## ExceptionQ

```
ExceptionQ(expr)
ExceptionQ(expr, tag)
ExceptionQ(expr, {tag1, tag2, ...})
```

> `True` if `expr` is an exception object, and one with the tag `tag`, or with one of the tags of the list; otherwise `False`.

A second argument which is not a string, a symbol or a non-empty list of them prints `ExceptionQ::invpars`, and the call stays unevaluated.

### Examples

```
>> ExceptionQ(Exception({"io", port}), port)
True

>> ExceptionQ(Exception({"io", port}), {"net", port})
True

>> ExceptionQ(17)
False
```

### Related terms
[Exception](Exception.md), [ExceptionTypes](ExceptionTypes.md), [ExceptionTypeRegisteredQ](ExceptionTypeRegisteredQ.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ExceptionQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ConfirmFunctions.java#L335)
