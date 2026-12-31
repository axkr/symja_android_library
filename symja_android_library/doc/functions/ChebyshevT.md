## ChebyshevT

```
ChebyshevT(n, x)
```

> is the polynomial `T_n(x)` with `T_n(Cos(t)) = Cos(n*t)`. These polynomials are known as the Chebyshev polynomials of the first kind.

See:  
* [Wikipedia - Chebyshev polynomials](https://en.wikipedia.org/wiki/Chebyshev_polynomials)
* [Fungrim - Chebyshev polynomials](http://fungrim.org/topic/Chebyshev_polynomials/)

### Examples

```
>> ChebyshevT(8, x)    
1-32*x^2+160*x^4-256*x^6+128*x^8  

>> ChebyshevT(n, 1)
1
```

The coefficients of the polynomials for `n = 0, 1, 2, ...`, each beginning with the constant term: [OEIS - A053120](https://oeis.org/A053120)

```
>> Flatten(Table(CoefficientList(ChebyshevT(n, x), x), {n, 0, 6}))
{1,0,1,-1,0,2,0,-3,0,4,1,0,-8,0,8,0,5,0,-20,0,16,-1,0,18,0,-48,0,32}
```

The values of the polynomials at `2`: [OEIS - A001075](https://oeis.org/A001075)

```
>> Table(ChebyshevT(n, 2), {n, 0, 12})
{1,2,7,26,97,362,1351,5042,18817,70226,262087,978122,3650401}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChebyshevT](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L287)
