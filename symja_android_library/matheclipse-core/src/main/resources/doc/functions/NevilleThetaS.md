## NevilleThetaS

```
NevilleThetaS(z, m)
```

> is the Neville theta S function, defined as `(2 EllipticK(m)/Pi) EllipticTheta(1, v, q)/(EllipticTheta(2, 0, q) EllipticTheta(3, 0, q) EllipticTheta(4, 0, q))`.

With `v = Pi z/(2 EllipticK(m))` and `q = EllipticNomeQ(m)`. Numbers are evaluated through `EllipticTheta`, also with arbitrary precision.

`JacobiSN(z, m)` is `NevilleThetaS(z, m)/NevilleThetaN(z, m)`.

### Examples

```
>> NevilleThetaS(z, 0)
Sin(z)

>> NevilleThetaS(0.7, 0.3)/NevilleThetaN(0.7, 0.3)
0.632305
```

### Related terms 
[NevilleThetaC](NevilleThetaC.md), [NevilleThetaD](NevilleThetaD.md), [NevilleThetaN](NevilleThetaN.md), `EllipticTheta`, [JacobiSN](JacobiSN.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NevilleThetaS](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L218)
