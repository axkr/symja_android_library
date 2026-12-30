## AugmentedSymmetricPolynomial

```
AugmentedSymmetricPolynomial({r1, ..., rm}, {x1, ..., xn})
```

> gives the sum of `x_i1^r1*...*x_im^rm` over all ordered tuples `(i1, ..., im)` of distinct indices.

```
AugmentedSymmetricPolynomial({{r11, ..., r1k}, ...}, {{x11, ..., x1k}, ...})
```

> gives the multivariate augmented symmetric polynomial over the rows of the second argument.

The empty partition gives `1`; a partition with more parts than variables gives `0`.

### Examples

```
>> AugmentedSymmetricPolynomial({3, 1}, {u, v, w})
u^3*v+u*v^3+u^3*w+v^3*w+u*w^3+v*w^3

>> AugmentedSymmetricPolynomial({1, 1}, {p, q, r, s})
2*p*q+2*p*r+2*q*r+2*p*s+2*q*s+2*r*s

>> AugmentedSymmetricPolynomial({2, 1}, {2, 3, 5})
220

>> AugmentedSymmetricPolynomial({{1, 0}, {0, 1}}, {{a, b}, {c, d}})
b*c+a*d
```

### Related terms 
[PowerSymmetricPolynomial](PowerSymmetricPolynomial.md), `SymmetricPolynomial`, `SymmetricReduction`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AugmentedSymmetricPolynomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L455)
