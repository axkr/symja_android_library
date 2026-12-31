## Gamma

```
Gamma(z) 
```

> is the gamma function on the complex number `z`.

```
Gamma(z, x) 
```

> is the upper incomplete gamma function.
 
```
Gamma(z, x0, x1) 
```

> is equivalent to `Gamma(z, x0) - Gamma(z, x1)`. 
      
See
* [Wikipedia - Gamma function](https://en.wikipedia.org/wiki/Gamma_function) 
* [Fungrim - Gamma function](http://fungrim.org/topic/Gamma_function/)
* [Wikipedia - Incomplete gamma function](https://en.wikipedia.org/wiki/Incomplete_gamma_function)

### Examples

```
>> Gamma(8)
5040

>> Gamma(1/2)
Sqrt(Pi)

>> Gamma(2.2)
1.1018024908797128
```

The decimal digits of the value at `1/4`: [OEIS - A068466](https://oeis.org/A068466)

```
>> First(RealDigits(Gamma(1/4), 10, 30))
{3,6,2,5,6,0,9,9,0,8,2,2,1,9,0,8,3,1,1,9,3,0,6,8,5,1,5,5,8,6}
```

### Related terms
[GammaRegularized](GammaRegularized.md), [InverseGammaRegularized](InverseGammaRegularized.md), [LogGamma](LogGamma.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Gamma](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L1970) 

* [Rule definitions of Gamma](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rules/GammaRules.m) 
