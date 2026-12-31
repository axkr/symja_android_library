## ContinuedFractionK

```
ContinuedFractionK(g, {k, kmin, kmax})
```

> gives `1/(g(kmin) + 1/(g(kmin+1) + ...))`.

```
ContinuedFractionK(f, g, {k, kmin, kmax})
```

> gives `f(kmin)/(g(kmin) + f(kmin+1)/(g(kmin+1) + ...))`.

With an infinite upper bound a continued fraction with constant `f` and `g` is the fixed point of `x = f/(g + x)`, and one with a constant `f` and a linear `g` is a quotient of Bessel functions. With a linear or quadratic `f` and a constant or linear `g` with rational coefficients the value is given if it is an expression in elementary functions and `Erfc`. `N` gives the numeric value of any other one which converges and has real terms.

### Examples

```
>> ContinuedFractionK(k, {k, 1, 4})
30/43

>> ContinuedFractionK(1, {n, 1, Infinity})
1/2*(-1+Sqrt(5))

>> ContinuedFractionK(1, k, {k, 1, Infinity})
BesselI(1,2)/BesselI(0,2)

>> ContinuedFractionK(1, 2*k+1, {k, 1, Infinity})
-1+Coth(1)

>> ContinuedFractionK(k, k, {k, 1, Infinity})
1/(-1+E)

>> ContinuedFractionK(k^2, 2*k+1, {k, 1, Infinity})
-1+4/Pi

>> N(ContinuedFractionK(k, 1, {k, 1, Infinity}))
0.525135
```

The denominators of the continued fraction `1/(1 + 1/(2 + 1/(3 + ...)))` which stops after `n` terms: [OEIS - A001040](https://oeis.org/A001040)

```
>> Table(Denominator(ContinuedFractionK(1, k, {k, 1, n})), {n, 1, 9})
{1,3,10,43,225,1393,9976,81201,740785}
```

### Related terms 
[ContinuedFraction](ContinuedFraction.md), [FromContinuedFraction](FromContinuedFraction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ContinuedFractionK](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L397)
