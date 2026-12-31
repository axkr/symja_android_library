## TraceScan

```
TraceScan(f, expr)
```

> applies `f` to every step of the evaluation of `expr`, wrapped in `HoldForm`, and returns the value of `expr`.

```
TraceScan(f, expr, form)
```

> applies `f` only to the steps which match `form`.

### Examples

```
>> TraceScan(Print, 2*3 + 1)
2*3
6
1+6
7
7

>> Module({c = 0}, TraceScan((c++) &, 2*3 + 1); c)
4
```

### Related terms 
[Trace](Trace.md), [TracePrint](TracePrint.md), [TraceDepth](TraceDepth.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TraceScan](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L546)
