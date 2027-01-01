## EllipticNomeQ

```
EllipticNomeQ(m)
```

> gives the nome `E^(-Pi*EllipticK(1-m)/EllipticK(m))` of the parameter `m`.

See
* [Wikipedia - Nome (mathematics)](https://en.wikipedia.org/wiki/Nome_(mathematics))

### Examples

```
>> EllipticNomeQ(0.37)
0.0288452

>> EllipticNomeQ({0, 1/2, 1})
{0,E^(-Pi),1}

>> Series(EllipticNomeQ(m), {m, 0, 4})
m/16+m^2/32+21/1024*m^3+31/2048*m^4+O(m)^5
```

### Related terms 
[EllipticK](EllipticK.md), `EllipticTheta`, [InverseEllipticNomeQ](InverseEllipticNomeQ.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EllipticNomeQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EllipticIntegrals.java#L2316)
