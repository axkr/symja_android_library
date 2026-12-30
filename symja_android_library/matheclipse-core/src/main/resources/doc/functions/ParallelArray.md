## ParallelArray

```
ParallelArray(f, n)
```

> evaluates like `Array`. The evaluation is sequential; the options `Method`, `DistributedContexts` and `ProgressReporting` are ignored.

### Examples

```
>> ParallelArray(h1, {2, 2}, Method -> "CoarsestGrained")
{{h1(1,1),h1(1,2)},{h1(2,1),h1(2,2)}}
```

### Related terms 
[Array](Array.md), [ParallelTable](ParallelTable.md), [ParallelDo](ParallelDo.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParallelArray](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L626)
