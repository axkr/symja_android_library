## MaxLimit

```
MaxLimit(f, x -> x0)
```

> gives the largest limit point of `f` as `x` approaches `x0`.

It is the limit if there is one, the larger one-sided limit at a finite point, or for a bounded oscillation like `a Sin(g)` with `g` growing without bound the largest value it comes close to.

### Examples

```
>> MaxLimit(Sin(1/x), x -> 0)
1

>> MaxLimit(Sign(x), x -> 0)
1

>> MaxLimit(2 + 3*Cos(x), x -> Infinity)
5
```

### Related terms 
[MinLimit](MinLimit.md), [Limit](Limit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MaxLimit](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L277)
