## NevilleThetaN

```
NevilleThetaN(z, m)
```

> is the Neville theta N function, defined as `EllipticTheta(4, v, q)/EllipticTheta(4, 0, q)`.

With `v = Pi z/(2 EllipticK(m))` and `q = EllipticNomeQ(m)`. Numbers are evaluated through `EllipticTheta`, also with arbitrary precision.

### Examples

```
>> NevilleThetaN(z, 1)
Cosh(z)
```

### Related terms 
[NevilleThetaS](NevilleThetaS.md), [NevilleThetaC](NevilleThetaC.md), [NevilleThetaD](NevilleThetaD.md), `EllipticTheta`, [JacobiSN](JacobiSN.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NevilleThetaN](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L218)
