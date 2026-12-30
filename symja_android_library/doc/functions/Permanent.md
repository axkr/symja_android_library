## Permanent

```
Permanent(m)
```

> is the permanent of a square matrix. It adds the products `m[[1,s(1)]]*...*m[[n,s(n)]]` for all permutations `s` of the columns, like the determinant but without its signs.

```
Permanent(m, Modulus -> n)
```

> gives the permanent modulo the integer `n`, in `[0, n)` for a positive and in `(n, 0]` for a negative `n`. The entries must be integers. `Modulus -> 0` (the default) gives the exact permanent.

```
Permanent(m, Method -> meth)
```

> uses the method `meth`: `"MixedCoefficient"` (or `"MemoizedExpansion"`), `"Glynn"`, `"Ryser"` or `Automatic`. Another value prints a message and leaves `Permanent` unevaluated.

- `"MixedCoefficient"` multiplies in one row at a time and keeps one partial permanent for each set of columns already used. A zero entry prunes every set it would add, so a sparse or banded matrix costs only its reachable column sets. Nothing is subtracted.
- `"Glynn"` is Glynn's formula, a signed sum over `2^(n-1)` sign vectors in Gray code order. It divides by `2^(n-1)`, so modulo an even number it runs as `"Ryser"`.
- `"Ryser"` is Ryser's inclusion-exclusion formula over the `2^n` column subsets in Gray code order.
- `Automatic` uses the column sets for a symbolic matrix. A numeric matrix which is at least half nonzero uses Glynn's formula; for other matrices the column sets are tried within a budget, and Glynn's formula takes over if they exceed it.

Integer and rational matrices are computed modulo word primes, combined by the Chinese remainder theorem. A symbolic matrix gives the expanded polynomial.

See:
* [Wikipedia - Permanent (mathematics)](https://en.wikipedia.org/wiki/Permanent_(mathematics))

### Examples

```
>> Permanent({{x,1,0},{y,x,1},{0,y,x}})
x^3+2*x*y

>> Permanent({{1/2,1},{2,1/3}})
13/6

>> Permanent({{3,-1,4},{1,5,-9},{5,3,0}}, Modulus->8)
4

>> Permanent(Table(If(Abs(i-j)<=1,1,0),{i,40},{j,40})) == Fibonacci(41)
True
```

The number of permutations of `n` elements which leave no element in its place is the permanent of the matrix with `0` on the diagonal and `1` elsewhere: [OEIS - A000166](https://oeis.org/A000166)

```
>> Table(Permanent(ConstantArray(1, {n, n}) - IdentityMatrix(n)), {n, 1, 8})
{0,1,2,9,44,265,1854,14833}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Permanent](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Permanent.java#L74)
