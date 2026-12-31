## HermiteH

```
HermiteH(n, x)
```

> returns the Hermite polynomial `H_n(x)`.


See:  
* [Wikipedia - Hermite polynomials](https://en.wikipedia.org/wiki/Hermite_polynomials)

### Examples

```   
>> HermiteH(8, x)    
1680-13440*x^2+13440*x^4-3584*x^6+256*x^8 
 
>> HermiteH(3, 1 + I)
-28+I*4    
```

The coefficients of the polynomials for `n = 0, 1, 2, ...`, each beginning with the constant term: [OEIS - A060821](https://oeis.org/A060821)

```
>> Flatten(Table(CoefficientList(HermiteH(n, x), x), {n, 0, 6}))
{1,0,2,-2,0,4,0,-12,0,8,12,0,-48,0,16,0,120,0,-160,0,32,-120,0,720,0,-480,0,64}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of HermiteH](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L3646) 
