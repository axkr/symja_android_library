## AsymptoticGreater

```
AsymptoticGreater(f, g, x -> x0)
```

> gives `True` if `g` is `o(f)`.

### Examples

```
>> AsymptoticGreater(Exp(x), x^10, x -> Infinity)
True
```

### Related terms 
[AsymptoticLess](AsymptoticLess.md), [AsymptoticLessEqual](AsymptoticLessEqual.md), [AsymptoticGreaterEqual](AsymptoticGreaterEqual.md), [AsymptoticEqual](AsymptoticEqual.md), [AsymptoticEquivalent](AsymptoticEquivalent.md), [Limit](Limit.md), [MaxLimit](MaxLimit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AsymptoticGreater](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L310)
