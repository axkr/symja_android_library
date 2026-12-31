## ParallelCases

```
ParallelCases(list, pattern)
```

> evaluates like `Cases`. The evaluation is sequential; the options `Method`, `DistributedContexts` and `ProgressReporting` are ignored.

### Examples

```
>> ParallelCases({1, a, 2, b}, _Integer)
{1,2}
```

### Related terms 
[Cases](Cases.md), [ParallelTable](ParallelTable.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParallelCases](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L626)
