## PolynomialQuotient

```
PolynomialQuotient(p, q, x)
```

> returns the polynomial quotient of the polynomials `p` and `q` for the variable `x`.

```
PolynomialQuotient(p, q, x, Modulus -> prime)
```

> returns the polynomial quotient of the polynomials `p` and `q` for the variable `x` modulus the `prime` integer.

A rational function `p = N/Q` of `x` with exact coefficients is divided too: the remainder is `N*Q^(-1)` modulo `q` (of lower degree than `q`) and the quotient is `(p - remainder)/q`, so `p == quotient*q + remainder` holds.

See
* [Wikipedia: Polynomial long division](https://en.wikipedia.org/wiki/Polynomial_long_division)

### Examples

```
>> PolynomialQuotient(x^2 + 7*x + 6, x^2-5*x-6, x) 
1
```

```
>> PolynomialQuotient((x^4+2)/x, x^2+1, x)
(2+x^2)/x
```

The quotient of `x^n - 1` and `x - 1` at `x = 3` is `(3^n - 1)/2`: [OEIS - A003462](https://oeis.org/A003462)

```
>> Table(PolynomialQuotient(x^n - 1, x - 1, x) /. x -> 3, {n, 1, 10})
{1,4,13,40,121,364,1093,3280,9841,29524}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolynomialQuotient](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Algebra.java#L7232)
