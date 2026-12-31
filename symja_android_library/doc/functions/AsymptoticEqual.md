## AsymptoticEqual

```
AsymptoticEqual(f, g, x -> x0)
```

> gives `True` if `f` is `O(g)` and `g` is `O(f)`.

### Examples

```
>> AsymptoticEqual(3*x^2 + x, x^2, x -> Infinity)
True
```

### Related terms 
[AsymptoticLess](AsymptoticLess.md), [AsymptoticLessEqual](AsymptoticLessEqual.md), [AsymptoticGreater](AsymptoticGreater.md), [AsymptoticGreaterEqual](AsymptoticGreaterEqual.md), [AsymptoticEquivalent](AsymptoticEquivalent.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticEqual](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
