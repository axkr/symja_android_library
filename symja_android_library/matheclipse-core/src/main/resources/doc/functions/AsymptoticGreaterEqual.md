## AsymptoticGreaterEqual

```
AsymptoticGreaterEqual(f, g, x -> x0)
```

> gives `True` if `g` is `O(f)`.

### Examples

```
>> AsymptoticGreaterEqual(x, x^2, x -> Infinity)
False
```

### Related terms 
[AsymptoticLess](AsymptoticLess.md), [AsymptoticLessEqual](AsymptoticLessEqual.md), [AsymptoticGreater](AsymptoticGreater.md), [AsymptoticEqual](AsymptoticEqual.md), [AsymptoticEquivalent](AsymptoticEquivalent.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticGreaterEqual](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
