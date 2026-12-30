## ChebyshevU

```
ChebyshevU(n, x)
```

> is the polynomial `U_n(x)` with `U_n(Cos(t)) = Sin((n+1)*t)/Sin(t)`. These polynomials are known as the Chebyshev polynomials of the second kind.

See:  
* [Wikipedia - Chebyshev polynomials](https://en.wikipedia.org/wiki/Chebyshev_polynomials)
* [Fungrim - Chebyshev polynomials](http://fungrim.org/topic/Chebyshev_polynomials/)

### Examples

```
>> ChebyshevU(8, x)    
1-40*x^2+240*x^4-448*x^6+256*x^8  
```






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChebyshevU](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L1577) 
