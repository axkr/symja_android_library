## AppellF3

```
AppellF3(a1, a2, b1, b2, c, x, y)
```

> gives Appell's hypergeometric function `Sum(Pochhammer(a1, m) Pochhammer(a2, n) Pochhammer(b1, m) Pochhammer(b2, n)/(Pochhammer(c, m+n) m! n!) x^m y^n)`.

Numbers with `Abs(x) < 1` and `Abs(y) < 1`, or for which the series terminates, are summed as a double series.

### Examples

```
>> AppellF3(1, 2, 1/2, 1/3, 3, 0.4, -0.5)
0.984154
```

### Related terms 
`AppellF1`, [AppellF2](AppellF2.md), [AppellF4](AppellF4.md), [Hypergeometric2F1](Hypergeometric2F1.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AppellF3](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L362)
