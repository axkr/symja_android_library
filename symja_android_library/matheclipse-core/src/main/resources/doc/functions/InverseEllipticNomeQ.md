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

### Related terms 
`EllipticNomeQ`, `EllipticTheta`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseEllipticNomeQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L284)
