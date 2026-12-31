## Prime

```
Prime(n)
```

> returns the `n`th prime number.

A large `n` is estimated by the inverse of Riemann's `R` function; one exact `PrimePi` there and a sieve over the gap give the prime. `n` may be up to `PrimePi(10^14)`.
 
See
* [Wikipedia - Prime number](https://en.wikipedia.org/wiki/Prime_number)
* [Wikipedia - Prime number theorem](https://en.wikipedia.org/wiki/Prime_number_theorem)
* [Wikipedia - Bertrand's postulate](https://en.wikipedia.org/wiki/Bertrand's_postulate)

### Examples

Note that the first prime is 2, not 1:
 
```
>> Prime(1)
2

>> Prime(167)
991
```

When given a list of integers, a list is returned:

```
>> Prime({5, 10, 15})
{11,29,47}
```

The first prime numbers: [OEIS - A000040](https://oeis.org/A000040)

```
>> Prime(Range(24))
{2,3,5,7,11,13,17,19,23,29,31,37,41,43,47,53,59,61,67,71,73,79,83,89}
```

The gaps between successive prime numbers: [OEIS - A001223](https://oeis.org/A001223)

```
>> Differences(Prime(Range(30)))
{1,2,2,4,2,4,2,4,6,2,6,4,2,4,6,6,2,6,4,2,6,4,6,8,4,2,4,2,4}
```

The prime numbers whose position in the list of primes is prime: [OEIS - A006450](https://oeis.org/A006450)

```
>> Prime(Prime(Range(18)))
{3,5,11,17,31,41,59,67,83,109,127,157,179,191,211,241,277,283}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Prime](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6752) 
