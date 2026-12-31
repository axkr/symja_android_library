## SiegelTheta

```
SiegelTheta(w, s)
```

> gives the Riemann theta function `Sum(E^(I*Pi*(n.w.n+2*n.s)))` over all integer vectors `n`. The matrix `w` is symmetric and its imaginary part positive definite.

```
SiegelTheta({v1, v2}, w, s)
```

> gives the theta function `Sum(E^(I*Pi*((n+v1).w.(n+v1)+2*(n+v1).(s+v2))))` with the characteristics `v1` and `v2`.

The function is evaluated for inexact arguments; `N(expr, d)` gives `d` digits.

See
* [Wikipedia - Theta function](https://en.wikipedia.org/wiki/Theta_function)

### Examples

```
>> SiegelTheta({{I, 1/2}, {1/2, 2*I}}, {0.1, 0.2})
```

For one dimension it is `EllipticTheta(3, Pi*s, E^(I*Pi*w))`.

```
>> N(SiegelTheta({{I}}, {0}), 40)
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SiegelTheta](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/SiegelTheta.java#L29)
