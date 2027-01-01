## InverseEllipticNomeQ

```
InverseEllipticNomeQ(q)
```

> gives the parameter `m` whose nome `EllipticNomeQ(m)` is `q`: `(EllipticTheta(2, 0, q)/EllipticTheta(3, 0, q))^4`.

### Examples

```
>> InverseEllipticNomeQ(EllipticNomeQ(0.37))
0.37
```

The nome of the parameter `1/2` is `E^(-Pi)`:

```
>> InverseEllipticNomeQ(E^(-Pi))
1/2
```

The series at `0` and the derivative there:

```
>> Series(InverseEllipticNomeQ(q), {q, 0, 4})
16*q-128*q^2+704*q^3-3072*q^4+O(q)^5

>> D(InverseEllipticNomeQ(q), q)/.q->0
16
```

### Related terms 
[EllipticNomeQ](EllipticNomeQ.md), `EllipticTheta`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseEllipticNomeQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L284)
