## PreemptProtect

```
PreemptProtect(expr)
```

> evaluates `expr`. Symja has no preemptive evaluations, so nothing is held back.

### Examples

```
>> PreemptProtect(3*4)
12
```

### Related terms 
`AbortProtect`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PreemptProtect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L288)
