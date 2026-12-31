## AppellF2

```
AppellF2(a, b1, b2, c1, c2, x, y)
```

> gives Appell's hypergeometric function `Sum(Pochhammer(a, m+n) Pochhammer(b1, m) Pochhammer(b2, n)/(Pochhammer(c1, m) Pochhammer(c2, n) m! n!) x^m y^n)`.

Numbers with `Abs(x) + Abs(y) < 1`, or for which the series terminates, are summed as a double series.

### Examples

```
>> AppellF2(a, b1, b2, c1, c2, x, 0)
Hypergeometric2F1(a,b1,c1,x)

>> AppellF2(1/2, 1, 2, 3, 4, 0.2, 0.3)
1.13465
```

### Related terms 
`AppellF1`, [AppellF3](AppellF3.md), [AppellF4](AppellF4.md), [Hypergeometric2F1](Hypergeometric2F1.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AppellF2](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L362)
