## NevilleThetaC

```
NevilleThetaC(z, m)
```

> is the Neville theta C function, defined as `EllipticTheta(2, v, q)/EllipticTheta(2, 0, q)`.

With `v = Pi z/(2 EllipticK(m))` and `q = EllipticNomeQ(m)`. Numbers are evaluated through `EllipticTheta`, also with arbitrary precision.

### Examples

```
>> NevilleThetaC(z, 0)
Cos(z)
```

### Related terms 
[NevilleThetaS](NevilleThetaS.md), [NevilleThetaD](NevilleThetaD.md), [NevilleThetaN](NevilleThetaN.md), `EllipticTheta`, [JacobiSN](JacobiSN.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NevilleThetaC](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L218)
