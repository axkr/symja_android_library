## DiscreteConvolve

```
DiscreteConvolve(f, g, n, m)
```

> gives the convolution `Sum(f(k) g(m - k), {k, -Infinity, Infinity})` of two sequences in `n`.

Two sequences with a factor `UnitStep(n)` give `Piecewise({{Sum(f(k) g(m - k), {k, 0, m}), m >= 0}}, 0)`.

### Examples

```
>> DiscreteConvolve(UnitStep(n), UnitStep(n), n, m)
Piecewise({{1+m,m>=0}},0)

>> DiscreteConvolve(DiscreteDelta(n - 2), f(n), n, m)
f(-2+m)
```

### Related terms 
[Convolve](Convolve.md), [ListConvolve](ListConvolve.md), [Sum](Sum.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DiscreteConvolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L1162)
