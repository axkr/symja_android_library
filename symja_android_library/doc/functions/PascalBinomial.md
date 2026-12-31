## PascalBinomial

```
PascalBinomial(n, k)
```

> gives the binomial coefficient continued as Pascal's triangle: `0` for a negative integer `k`, otherwise `Binomial(n, k)`.

### Examples

```
>> PascalBinomial(-3, 2)
6

>> PascalBinomial(-3, -2)
0
```

The central binomial coefficients for `n = 0, 1, 2, ...`: [OEIS - A000984](https://oeis.org/A000984)

```
>> Table(PascalBinomial(2*n, n), {n, 0, 10})
{1,2,6,20,70,252,924,3432,12870,48620,184756}
```

### Related terms 
[Binomial](Binomial.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PascalBinomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L232)
