## ParallelDo

```
ParallelDo(expr, {i, imin, imax})
```

> evaluates like `Do`. The evaluation is sequential; the options `Method`, `DistributedContexts` and `ProgressReporting` are ignored.

### Examples

```
>> ParallelDo(Print(i^2), {i, 3})
1
4
9
```

### Related terms 
[Do](Do.md), [ParallelTable](ParallelTable.md), [ParallelArray](ParallelArray.md), [ParallelCases](ParallelCases.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParallelDo](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L626)
