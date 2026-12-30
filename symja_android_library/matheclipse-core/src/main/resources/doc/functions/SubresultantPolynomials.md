## SubresultantPolynomials

```
SubresultantPolynomials(p, q, x)
```

> gives the list of subresultant polynomials `S_0, ..., S_n` of the polynomials `p` and `q` in `x`, where `n` is the degree of `q`.

```
SubresultantPolynomials(p, q, x, Modulus -> m)
```

> reduces the coefficients modulo the integer `m`.

The degree of `p` must not be less than the degree of `q`. The coefficient of `x^j` in `S_j` is the `j`-th principal subresultant coefficient, which `Subresultants` returns, and `S_0` is the resultant. The last entry is `lc(q)^(m-n-1)*q`, or `q/lc(q)` if both degrees are equal.

### Examples

```
>> SubresultantPolynomials(x^3 - 3*x + 2, x^2 - 5*x + 6, x)
{80,-28+16*x,6-5*x+x^2}

>> SubresultantPolynomials(x^3 + p*x + q, 3*x^2 + p, x)
{4*p^3+27*q^2,9*q+6*p*x,p+3*x^2}

>> SubresultantPolynomials(x^3 + 4*x, -2*x^3 + x - 1, x)
{-325,-9+81*x,-1+9*x,1/2*(1-x+2*x^3)}

>> SubresultantPolynomials(x^4 - 2, x^2 + 3*x - 1, x, Modulus -> 7)
{5,6+5*x,6+3*x+x^2}
```

### Related terms 
[Subresultants](Subresultants.md), [SubresultantPolynomialRemainders](SubresultantPolynomialRemainders.md), [Resultant](Resultant.md), [Discriminant](Discriminant.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SubresultantPolynomials](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L167)
