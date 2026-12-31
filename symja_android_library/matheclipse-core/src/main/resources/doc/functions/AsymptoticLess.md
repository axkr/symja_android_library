## AsymptoticLess

```
AsymptoticLess(f, g, x -> x0)
```

> gives `True` if `f` is `o(g)`, i.e. `Limit(f/g, x -> x0)` is `0`.

### Examples

```
>> AsymptoticLess(x, x^2, x -> Infinity)
True

>> AsymptoticLess(x^2, x, x -> Infinity)
False
```

### Related terms 
[AsymptoticLessEqual](AsymptoticLessEqual.md), [AsymptoticGreater](AsymptoticGreater.md), [AsymptoticGreaterEqual](AsymptoticGreaterEqual.md), [AsymptoticEqual](AsymptoticEqual.md), [AsymptoticEquivalent](AsymptoticEquivalent.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticLess](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
