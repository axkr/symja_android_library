## EllipticPi

```
EllipticPi(n,m)
```

> is the integral of `1/((1-n*Sin(t)^2)*Sqrt(1-m*Sin(t)^2))` over `t` from `0` to `Pi/2`, the complete elliptic integral `Pi` of the third kind.

```
EllipticPi(n, phi, m)
```

> is the incomplete elliptic integral: the same integral with the upper limit `phi`. 
   

See
* [Wikipedia - Elliptic integral - Complete elliptic integral of the third kind](https://en.wikipedia.org/wiki/Elliptic_integral#Complete_elliptic_integral_of_the_third_kind)
* [Fungrim - Legendre elliptic integrals](http://fungrim.org/topic/Legendre_elliptic_integrals/)

### Examples

```
>> EllipticPi(n,Pi/2,x)
EllipticPi(n,x) 
```







### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EllipticPi](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EllipticIntegrals.java#L1476) 
