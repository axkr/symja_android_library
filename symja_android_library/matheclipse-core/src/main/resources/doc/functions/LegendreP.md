## LegendreP

```
LegendreP(n, x)
```

> returns the Legendre polynomial `P_n(x)`.

See  
* [Wikipedia - Legendre polynomials](https://en.wikipedia.org/wiki/Legendre_polynomials)
* [Fungrim - Legendre polynomials](http://fungrim.org/topic/Legendre_polynomials/)
 
### Examples

```
>> LegendreP(4, x)    
3/8-15/4*x^2+35/8*x^4
```

The values of the polynomials at `3` are the central Delannoy numbers: [OEIS - A001850](https://oeis.org/A001850)

```
>> Table(LegendreP(n, 3), {n, 0, 10})
{1,3,13,63,321,1683,8989,48639,265729,1462563,8097453}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LegendreP](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L4494) 
