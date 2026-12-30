## AppellF4

```
AppellF4(a, b, c1, c2, x, y)
```

> gives Appell's hypergeometric function `Sum(Pochhammer(a, m+n) Pochhammer(b, m+n)/(Pochhammer(c1, m) Pochhammer(c2, n) m! n!) x^m y^n)`.

Numbers with `Sqrt(Abs(x)) + Sqrt(Abs(y)) < 1`, or for which the series terminates, are summed as a double series.

### Examples

```
>> N(AppellF4(1/2, 1, 2, 3, 1/10, 1/5), 25)
1.069706943330583917909136
```

### Related terms 
`AppellF1`, [AppellF2](AppellF2.md), [AppellF3](AppellF3.md), [Hypergeometric2F1](Hypergeometric2F1.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AppellF4](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L362)
