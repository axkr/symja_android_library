## BesselJZero

```
BesselJZero(n, z) 
```

> is the `k`th zero of the `BesselJ(n,z)` function. 

See
* [Wikipedia - Bessel function](https://en.wikipedia.org/wiki/Bessel_function)
* [Fungrim - Bessel functions](http://fungrim.org/topic/Bessel_functions/)

### Examples

```
>> BesselJZero(1.3, 3)
10.61381
```

The decimal digits of the first positive zero of `BesselJ(0, x)`: [OEIS - A115368](https://oeis.org/A115368)

```
>> First(RealDigits(N(BesselJZero(0, 1), 40), 10, 30))
{2,4,0,4,8,2,5,5,5,7,6,9,5,7,7,2,7,6,8,6,2,1,6,3,1,8,7,9,3,2}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of BesselJZero](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BesselFunctions.java#L801) 
