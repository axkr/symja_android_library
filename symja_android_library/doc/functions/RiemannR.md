## RiemannR

```
RiemannR(x)
```

> gives Riemann's prime counting function `Sum(MoebiusMu(n)/n LogIntegral(x^(1/n)), {n, 1, Infinity})`.

It is computed for machine numbers `x > 0` with Gram's series.

### Examples

```
>> RiemannR(100.0)
25.66163

>> N(RiemannR(1000))
168.3594
```

`RiemannR(10^n)` rounded to integers is a good estimate of the number of primes up to `10^n`: [OEIS - A057793](https://oeis.org/A057793)

```
>> Table(Round(RiemannR(10.0^n)), {n, 1, 8})
{5,26,168,1227,9587,78527,664667,5761552}
```

### Related terms 
[PrimePi](PrimePi.md), [LogIntegral](LogIntegral.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RiemannR](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LFunctions.java#L46)
