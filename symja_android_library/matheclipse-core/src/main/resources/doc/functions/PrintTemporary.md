## PrintTemporary

```
PrintTemporary(expr, ...)
```

> prints like `Print`. In a console there is no temporary output, so the line stays.

### Examples

```
>> PrintTemporary("temp ", 1 + 1)
temp 2
```

### Related terms 
[Print](Print.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PrintTemporary](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L614)
