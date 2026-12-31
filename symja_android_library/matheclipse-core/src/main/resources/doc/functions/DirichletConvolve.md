## DirichletConvolve

```
DirichletConvolve(f, g, n, m)
```

> gives the Dirichlet convolution `Sum(f(d)*g(m/d), d divides m)` of the expressions `f` and `g` in `n` at the positive integer `m`.

See:
* [Wikipedia - Dirichlet convolution](https://en.wikipedia.org/wiki/Dirichlet_convolution)

### Examples

```
>> DirichletConvolve(1, 1, n, 12)
6

>> DirichletConvolve(MoebiusMu(n), n, n, 30)
8

>> DirichletConvolve(f(n), g(n), n, 6)
f(6)*g(1)+f(3)*g(2)+f(2)*g(3)+f(1)*g(6)

>> DirichletConvolve(n^2, 3, n, m)
3*DivisorSigma(2,m)
```

The Dirichlet convolution of `MoebiusMu(n)` and `n^2` is the Jordan function `J_2(n)`: [OEIS - A007434](https://oeis.org/A007434)

```
>> Table(DirichletConvolve(MoebiusMu(k), k^2, k, n), {n, 1, 12})
{1,3,8,12,24,24,48,48,72,72,120,96}
```

### Related terms
[DivisorSum](DivisorSum.md), [Divisors](Divisors.md), [MoebiusMu](MoebiusMu.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DirichletConvolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L787)
