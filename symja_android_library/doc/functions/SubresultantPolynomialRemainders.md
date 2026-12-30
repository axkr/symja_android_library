## SubresultantPolynomialRemainders

```
SubresultantPolynomialRemainders(p, q, x)
```

> is the subresultant polynomial remainder sequence of two polynomials: the remainders which the Euclidean algorithm finds for `p` and `q` as polynomials in `x`, scaled with the subresultant method.

```
SubresultantPolynomialRemainders(p, q, x, Modulus -> m)
```

> computes the sequence over the integers modulo `m`.

The sequence starts with `p` and `q`. Each further entry is the pseudo-remainder of the two entries before it, divided by the factor of the subresultant algorithm, so the coefficients stay polynomials in the parameters. The sequence ends with the last non-zero remainder; if the degrees drop by one in every step, that is the resultant up to sign.

### Examples

```
>> SubresultantPolynomialRemainders(x^5 - 3*x^3 + x - 4, 2*x^3 + x^2 - 1, x)
{-4+x-3*x^3+x^5,-1+x^2+2*x^3,43-6*x-15*x^2,-12+159*x,4771}

>> SubresultantPolynomialRemainders(x^3 + p*x + q, 3*x^2 + p, x)
{q+p*x+x^3,p+3*x^2,9*q+6*p*x,4*p^3+27*q^2}

>> SubresultantPolynomialRemainders(x^3 - 1, x - 1, x)
{-1+x^3,-1+x}
```

### Related terms 
[SubresultantPolynomials](SubresultantPolynomials.md), [Subresultants](Subresultants.md), [PolynomialRemainder](PolynomialRemainder.md), [PolynomialGCD](PolynomialGCD.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SubresultantPolynomialRemainders](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L274)
