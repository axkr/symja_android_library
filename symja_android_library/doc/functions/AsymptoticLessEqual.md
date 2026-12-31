## AsymptoticLessEqual

```
AsymptoticLessEqual(f, g, x -> x0)
```

> gives `True` if `f` is `O(g)`, i.e. `MaxLimit(Abs(f/g), x -> x0)` is finite.

### Examples

```
>> AsymptoticLessEqual(Sin(x), 1, x -> Infinity)
True

>> AsymptoticLessEqual(3*x^2 + x, x^2, x -> Infinity)
True
```

### Related terms 
[AsymptoticLess](AsymptoticLess.md), [AsymptoticGreater](AsymptoticGreater.md), [AsymptoticGreaterEqual](AsymptoticGreaterEqual.md), [AsymptoticEqual](AsymptoticEqual.md), [AsymptoticEquivalent](AsymptoticEquivalent.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticLessEqual](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
