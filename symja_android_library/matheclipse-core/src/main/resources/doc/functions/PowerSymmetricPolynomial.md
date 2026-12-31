## PowerSymmetricPolynomial

```
PowerSymmetricPolynomial(r, {x1, x2, ..., xn})
```

> gives the power sum `x1^r + x2^r + ... + xn^r`.

```
PowerSymmetricPolynomial({r1, ..., rk}, {{x11, ..., x1k}, {x21, ..., x2k}, ...})
```

> gives the multivariate power sum `x11^r1*...*x1k^rk + x21^r1*...*x2k^rk + ...`.

`PowerSymmetricPolynomial(r)` is the formal power sum and stays unevaluated.

### Examples

```
>> PowerSymmetricPolynomial(4, {u, v, w})
u^4+v^4+w^4

>> PowerSymmetricPolynomial(m, {a, b})
a^m+b^m

>> PowerSymmetricPolynomial({3, 1}, {{a, b}, {c, d}, {e, f}})
a^3*b+c^3*d+e^3*f

>> PowerSymmetricPolynomial({1, 2}, {{2, 3}, {4, 5}})
118
```

### Related terms 
[AugmentedSymmetricPolynomial](AugmentedSymmetricPolynomial.md), `SymmetricPolynomial`, `SymmetricReduction`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PowerSymmetricPolynomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L401)
