## QGamma

```
QGamma(z, q)
```

> is the q-analog of the gamma function, defined as `(1-q)^(1-z) QPochhammer(q, q)/QPochhammer(q^z, q)`.

For a positive integer `z` it is the q-factorial `Product((1 - q^k)/(1 - q), {k, 1, z-1})`.

### Examples

```
>> QGamma(5, 1/2)
315/64

>> QGamma(3, q)
1+q

>> QGamma(2.5, 0.3)
1.12395
```

### Related terms 
`QPochhammer`, [QFactorial](QFactorial.md), [Gamma](Gamma.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of QGamma](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L162)
