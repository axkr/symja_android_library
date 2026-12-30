## MinkowskiQuestionMark

```
MinkowskiQuestionMark(x)
```

> is the Minkowski question-mark function `?(x)`. Its value is `a0 + 2 Sum((-1)^(k+1) 2^-(a1+...+ak))` for the continued fraction `{a0, a1, ...}` of `x`, as `ContinuedFraction` gives it.

The value is exact for rational numbers and quadratic irrationals.

### Examples

```
>> MinkowskiQuestionMark(3/5)
5/8

>> MinkowskiQuestionMark(Sqrt(2))
7/5

>> MinkowskiQuestionMark(0.6)
0.625
```

### Related terms 
[ContinuedFraction](ContinuedFraction.md), [CantorStaircase](CantorStaircase.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MinkowskiQuestionMark](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FractalNumberFunctions.java#L161)
