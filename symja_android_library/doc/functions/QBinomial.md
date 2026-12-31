## QBinomial

```
QBinomial(n, m, q)
```

> gives the Gaussian (q-)binomial coefficient `QPochhammer(q, q, n)/(QPochhammer(q, q, m)*QPochhammer(q, q, n-m))` for integer `n`, `m` and a number `q`. A symbolic `q` stays unevaluated (except `m == 0`); `FunctionExpand` gives the `QPochhammer` form.

See:
* [Wikipedia - Gaussian binomial coefficient](https://en.wikipedia.org/wiki/Gaussian_binomial_coefficient)

### Examples

```
>> QBinomial(5, 2, q)
QBinomial(5,2,q)

>> FunctionExpand(QBinomial(n, k, q))
(QPochhammer(q^(1+k),q)*QPochhammer(q^(1-k+n),q))/(QPochhammer(q,q)*QPochhammer(q^(1+n),q))

>> QBinomial(5, 2, 2)
155
```

The number of two-dimensional subspaces of a vector space of dimension `n` over the field with two elements, for `n = 2, 3, 4, ...`: [OEIS - A006095](https://oeis.org/A006095)

```
>> Map(QBinomial(#, 2, 2) &, Range(2, 12))
{1,7,35,155,651,2667,10795,43435,174251,698027,2794155}
```

### Related terms
[QFactorial](QFactorial.md), `QPochhammer`, [Binomial](Binomial.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of QBinomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L696)
