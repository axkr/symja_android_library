## TotalLayer

```
TotalLayer()
```

> is a layer of a neural net which adds up the arrays it gets.

```
TotalLayer()[{a1, a2, ...}]
```

> gives the sum `a1 + a2 + ...` of the numeric arrays `ai`, which have the same dimensions, as machine-precision numbers.

Arrays with different dimensions print `TotalLayer::incseqlen` and give `$Failed`. Symja has no neural nets; other inputs stay unevaluated.

### Examples

```
>> TotalLayer()[{{1, 2}, {3, 4}, {5, 6}}]
{9.0,12.0}
```

### Related terms
[Total](Total.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TotalLayer](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumericArrayFunctions.java#L42)
