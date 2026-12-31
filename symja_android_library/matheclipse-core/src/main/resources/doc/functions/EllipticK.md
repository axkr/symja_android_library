## EllipticK

```
EllipticK(z)
```

> is the integral of `1/Sqrt(1-z*Sin(t)^2)` over `t` from `0` to `Pi/2`. It is called the complete elliptic integral `K`. 
   

See
* [Wikipedia - Elliptic integral - Complete elliptic integral of the first kind](https://en.wikipedia.org/wiki/Elliptic_integral#Complete_elliptic_integral_of_the_first_kind)
* [Fungrim - Legendre elliptic integrals](http://fungrim.org/topic/Legendre_elliptic_integrals/)

### Examples

```
>> Table(EllipticK(x+I), {x,-1.0, 1.0, 1/4})
{1.26549+I*0.16224,1.30064+I*0.18478,1.33866+I*0.21305,1.37925+I*0.24904,1.42127+I*0.29538,1.46203+I*0.35524,1.49611+I*0.43136,1.51493+I*0.52354,1.50924+I*0.62515}
```

The decimal digits of the value at `1/2`: [OEIS - A093341](https://oeis.org/A093341)

```
>> First(RealDigits(EllipticK(1/2), 10, 30))
{1,8,5,4,0,7,4,6,7,7,3,0,1,3,7,1,9,1,8,4,3,3,8,5,0,3,4,7,1,9}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EllipticK](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EllipticIntegrals.java#L1208) 
