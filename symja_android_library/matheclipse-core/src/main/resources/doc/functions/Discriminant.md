## Discriminant

```
Discriminant(poly, var)
```

> combines the coefficients of `poly` to an expression which is zero exactly when `poly`, as a polynomial in `var`, has a multiple root.

```
Discriminant(poly, var, Modulus->n)
```

> reduces the integer coefficients of the discriminant modulo `n`.

See:  
* [Wikipedia - Discriminant](https://en.wikipedia.org/wiki/Discriminant)
 
### Examples

```
>> Discriminant(a*x^2+b*x+c,x)
b^2-4*a*c

>> Discriminant(a*x^2+b*x+c, x, Modulus->3)
b^2+2*a*c
```






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Discriminant](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PolynomialFunctions.java#L2127) 
