## TracePrint

```
TracePrint(expr)
```

> prints the steps of the evaluation of `expr`, indented by one space per level, and returns the value of `expr`.

```
TracePrint(expr, form)
```

> prints only the steps which match `form`.

The option `TraceDepth -> n` prints only the steps in the first `n` levels.

### Examples

```
>> TracePrint(1 + 2 + 3)
 1+2+3
 6
6
```

### Related terms 
[Trace](Trace.md), [TraceScan](TraceScan.md), [TraceDepth](TraceDepth.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TracePrint](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L546)
