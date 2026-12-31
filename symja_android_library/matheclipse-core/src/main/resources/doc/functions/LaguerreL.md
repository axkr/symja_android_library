## LaguerreL

```
LaguerreL(n, x)
```

> returns the Laguerre polynomial `L_n(x)`.

See
* [Wikipedia - Laguerre polynomials](https://en.wikipedia.org/wiki/Laguerre_polynomials)

### Examples

```
>> LaguerreL(8, x)    
1-8*x+14*x^2-28/3*x^3+35/12*x^4-7/15*x^5+7/180*x^6-x^7/630+x^8/40320
```

The coefficients of the polynomials multiplied by `n!`, for `n = 0, 1, 2, ...`: [OEIS - A021009](https://oeis.org/A021009)

```
>> Flatten(Table(n!*CoefficientList(LaguerreL(n, x), x), {n, 0, 5}))
{1,1,-1,2,-4,1,6,-18,9,-1,24,-96,72,-16,1,120,-600,600,-200,25,-1}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LaguerreL](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L4134) 
