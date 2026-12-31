## MoebiusMu

```
MoebiusMu(expr)
```

> calculate the Möbius function.


* `MoebiusMu(n) = 1` if `n` is a square-free integer with an even number of prime factors.
* `MoebiusMu(n) = −1` if `n` is a square-free integer with an odd number of prime factors.
* `MoebiusMu(n) = 0` if `n` has a squared prime factor.

See:
* [Wikipedia - Möbius function](https://en.wikipedia.org/wiki/M%C3%B6bius_function)

### Examples

```
>> MoebiusMu(30)
-1

>> FactorInteger(30)
{{2,1},{3,1},{5,1}}
```

The values of the Moebius function for `n = 1, 2, 3, ...`: [OEIS - A008683](https://oeis.org/A008683)

```
>> MoebiusMu(Range(20))
{1,-1,-1,0,-1,1,-1,0,0,1,-1,0,-1,1,1,0,-1,0,-1,0}
```

The sums of the first `n` values are the values of the Mertens function: [OEIS - A002321](https://oeis.org/A002321)

```
>> Accumulate(MoebiusMu(Range(20)))
{1,0,-1,-1,-2,-1,-2,-2,-2,-1,-2,-2,-3,-2,-1,-1,-2,-2,-3,-3}
```

The numbers which are divisible by a square greater than `1`: [OEIS - A013929](https://oeis.org/A013929)

```
>> Select(Range(64), MoebiusMu(#) == 0 &)
{4,8,9,12,16,18,20,24,25,27,28,32,36,40,44,45,48,49,50,52,54,56,60,63,64}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MoebiusMu](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L5935) 
