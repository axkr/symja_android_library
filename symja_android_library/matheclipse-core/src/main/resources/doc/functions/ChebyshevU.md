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

The coefficients of the polynomials for `n = 0, 1, 2, ...`, each beginning with the constant term: [OEIS - A053117](https://oeis.org/A053117)

```
>> Flatten(Table(CoefficientList(ChebyshevU(n, x), x), {n, 0, 6}))
{1,0,2,-1,0,4,0,-4,0,8,1,0,-12,0,16,0,6,0,-32,0,32,-1,0,24,0,-80,0,64}
```

The values of the polynomials at `2`: [OEIS - A001353](https://oeis.org/A001353)

```
>> Table(ChebyshevU(n, 2), {n, 0, 12})
{1,4,15,56,209,780,2911,10864,40545,151316,564719,2107560,7865521}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChebyshevU](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L414) 
