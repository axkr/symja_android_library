## ContinuedFractionK

```
ContinuedFractionK(g, {k, kmin, kmax})
```

> gives `1/(g(kmin) + 1/(g(kmin+1) + ...))`.

```
ContinuedFractionK(f, g, {k, kmin, kmax})
```

> gives `f(kmin)/(g(kmin) + f(kmin+1)/(g(kmin+1) + ...))`.

With an infinite upper bound only constant positive `f` and `g` are evaluated: the result is the positive fixed point of `x = f/(g + x)`.

### Examples

```
>> ContinuedFractionK(k, {k, 1, 4})
30/43

>> ContinuedFractionK(1, {n, 1, Infinity})
1/2*(-1+Sqrt(5))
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
