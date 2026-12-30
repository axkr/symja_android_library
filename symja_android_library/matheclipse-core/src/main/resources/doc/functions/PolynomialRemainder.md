## PolynomialRemainder

```
PolynomialRemainder(p, q, x)
```

> returns the polynomial remainder of the polynomials `p` and `q` for the variable `x`.

```
PolynomialRemainder(p, q, x, Modulus -> prime)
```

> returns the polynomial remainder of the polynomials `p` and `q` for the variable `x` modulus the `prime` integer.

A rational function `p = N/Q` of `x` with exact coefficients is divided too: the remainder is `N*Q^(-1)` modulo `q` (of lower degree than `q`) and the quotient is `(p - remainder)/q`, so `p == quotient*q + remainder` holds.

See
* [Wikipedia: Polynomial long division](https://en.wikipedia.org/wiki/Polynomial_long_division)
 
### Examples

```
>> PolynomialRemainder(x^2 + 7*x + 6, x^2-5*x-6, x)
12+12*x
```

```
>> PolynomialRemainder((x^4+2)/x, x^2+1, x)
-3*x
```

The remainder of `x^n` divided by `x^2 - x - 1` is `Fibonacci(n)*x + Fibonacci(n - 1)`: [OEIS - A000045](https://oeis.org/A000045)

```
>> Table(Coefficient(PolynomialRemainder(x^n, x^2 - x - 1, x), x), {n, 1, 14})
{1,1,2,3,5,8,13,21,34,55,89,144,233,377}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolynomialRemainder](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Algebra.java#L7888)
