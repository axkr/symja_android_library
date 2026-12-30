## RootApproximant

```
RootApproximant(x)
```

> finds an algebraic number approximating a numeric value `x`.

```
RootApproximant(x, n)
```

> tries only algebraic numbers up to degree `n`.

The candidates of degree 1 are the convergents of the continued fraction of `x`. The polynomials of
higher degree are found with lattice basis reduction. For a degree `d` the rows
`(e(i) | round(K * Re(x^i)) | round(K * Im(x^i)))` span a lattice whose short vectors are the
coefficient vectors of the polynomials which nearly vanish at `x`. The scaling factor `K` is
derived from the precision of `x`.

There are about `2^b` polynomials whose coefficients take `b` bits to write down, so a candidate says
something about `x` only if its root agrees with `x` to clearly more bits than that. The candidate with
the largest excess is returned, whatever its degree. If there is none, `x` is returned unchanged. Increasing the precision of
the input therefore increases the chance of finding the algebraic number, and reduces the chance of
a wrong answer.

See
* [Wikipedia - Algebraic number](https://en.wikipedia.org/wiki/Algebraic_number)
* [Wikipedia - Integer relation algorithm](https://en.wikipedia.org/wiki/Integer_relation_algorithm)

### Examples

```
>> RootApproximant(0.1)
1/10

>> RootApproximant(N(Sqrt(2)))
Sqrt(2)

>> RootApproximant(N(GoldenRatio))
1/2+Sqrt(5)/2
```

Numbers of higher degree are returned as `Root` objects:

```
>> RootApproximant(1.3247179572447)
Root(-1-#1+#1^3&,1,0)

>> RootApproximant(N(2^(1/5),30))
Root(-2+#1^5&,1,0)
```

The error of a candidate is relative to the size of the number:

```
>> RootApproximant({0.00002, N(700*Sqrt(3))})
{1/50000,700*Sqrt(3)}
```

A transcendental number is returned unchanged:

```
>> RootApproximant(N(Pi,30))
3.14159265358979323846264338328
```

With a given degree bound it is approximated by a rational number:

```
>> RootApproximant(N(Pi), 1)
80143857/25510582
```

`RootApproximant` is `Listable`:

```
>> RootApproximant({0.5, N(Sqrt(3))})
{1/2,Sqrt(3)}
```

### Related terms

[AlgebraicNumberQ](AlgebraicNumberQ.md), [LatticeReduce](LatticeReduce.md), `MinimalPolynomial`, [Rationalize](Rationalize.md), `Root`, `RootReduce`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RootApproximant](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/RootApproximant.java#L52)
