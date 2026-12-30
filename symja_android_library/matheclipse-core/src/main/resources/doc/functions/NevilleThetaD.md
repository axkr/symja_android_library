## NevilleThetaD

```
NevilleThetaD(z, m)
```

> is the Neville theta D function, defined as `EllipticTheta(3, v, q)/EllipticTheta(3, 0, q)`.

With `v = Pi z/(2 EllipticK(m))` and `q = EllipticNomeQ(m)`. Numbers are evaluated through `EllipticTheta`, also with arbitrary precision.

### Examples

```
>> NevilleThetaD(0, m)
1
```

### Related terms 
[NevilleThetaS](NevilleThetaS.md), [NevilleThetaC](NevilleThetaC.md), [NevilleThetaN](NevilleThetaN.md), `EllipticTheta`, [JacobiSN](JacobiSN.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NevilleThetaD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L218)
