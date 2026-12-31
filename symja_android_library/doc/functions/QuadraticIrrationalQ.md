## QuadraticIrrationalQ

```
QuadraticIrrationalQ(expr)
```

> returns `True`, if the `expr` has the value `(p + s * Sqrt(d)) / q` for integers `p,q,d,s`, where `d` is positive and not a square.

See
* [Wikipedia - Quadratic irrational number](https://en.wikipedia.org/wiki/Quadratic_irrational_number)
* [Wikipedia - Periodic continued fraction](https://en.wikipedia.org/wiki/Periodic_continued_fraction)

### Examples

```
>> QuadraticIrrationalQ(5*Sqrt(11))
True

>> QuadraticIrrationalQ((7*Sqrt(2) + 1)/11)
True

>> QuadraticIrrationalQ({GoldenRatio, 1/(1 + Sqrt(2)), Sqrt(3 + 2*Sqrt(2))})
{True,True,True}

>> QuadraticIrrationalQ(42)
False
```

### Related terms

[ContinuedFraction](ContinuedFraction.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of QuadraticIrrationalQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L7243)
