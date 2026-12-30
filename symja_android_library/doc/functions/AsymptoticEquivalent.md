## AsymptoticEquivalent

```
AsymptoticEquivalent(f, g, x -> x0)
```

> gives `True` if `Limit(f/g, x -> x0)` is `1`.

### Examples

```
>> AsymptoticEquivalent(Sin(x), x, x -> 0)
True

>> AsymptoticEquivalent(2*x, x, x -> 0)
False
```

### Related terms 
[AsymptoticLess](AsymptoticLess.md), [AsymptoticLessEqual](AsymptoticLessEqual.md), [AsymptoticGreater](AsymptoticGreater.md), [AsymptoticGreaterEqual](AsymptoticGreaterEqual.md), [AsymptoticEqual](AsymptoticEqual.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticEquivalent](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
