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

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChebyshevT](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L287)
