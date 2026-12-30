## MinLimit

```
MinLimit(f, x -> x0)
```

> gives the smallest limit point of `f` as `x` approaches `x0`.

### Examples

```
>> MinLimit(Sin(1/x), x -> 0)
-1

>> MinLimit(Sign(x), x -> 0)
-1
```

### Related terms 
[MaxLimit](MaxLimit.md), [Limit](Limit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MinLimit](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L277)
