## PolynomialQuotientRemainder

```
PolynomialQuotientRemainder(p, q, x)
```

> returns a list with the polynomial quotient and remainder of the polynomials `p` and `q` for the variable `x`.

```
PolynomialQuotientRemainder(p, q, x, Modulus -> prime)
```

> returns list with the polynomial quotient and remainder of the polynomials `p` and `q` for the variable `x` modulus the `prime` integer.

A rational function `p = N/Q` of `x` with exact coefficients is divided too: the remainder is `N*Q^(-1)` modulo `q` (of lower degree than `q`) and the quotient is `(p - remainder)/q`, so `p == quotient*q + remainder` holds.

See
* [Wikipedia: Polynomial long division](https://en.wikipedia.org/wiki/Polynomial_long_division)

### Examples

```
>> PolynomialQuotientRemainder(x^2 + 7*x + 6, x^2-5*x-6, x) 
{1,12+12*x}
```

```
>> PolynomialQuotientRemainder((x^4+2)/x, x^2+1, x)
{(2+x^2)/x,-3*x}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolynomialQuotientRemainder](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Algebra.java#L7335)
