## Release

```
Release(expr)
```

> is the older name of `ReleaseHold(expr)`.

### Examples

```
>> Release(Hold(1 + 2))
3
```

### Related terms 
[ReleaseHold](ReleaseHold.md), [Hold](Hold.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Release](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L310)
