## PrimePi

```
PrimePi(x)
```

> counts the primes `p` with `p <= x`.

```
PrimePi(x, Method -> "...")
```

> uses the method to do the calculation. Methods are `Sieve`, `LucyHedgehog` and `LMO`. The default `Method->Automatic` sieves small `x` and uses the Lagarias-Miller-Odlyzko method above; `x` may be up to `10^14`.

A real `x` is floored, `PrimePi(Infinity)` is `Infinity` and `PrimePi(-Infinity)` is `0`.

See
* [Wikipedia - Prime-counting function](https://en.wikipedia.org/wiki/Prime-counting_function)
* [Wikipedia - On the Number of Primes Less Than a Given Magnitude](https://en.wikipedia.org/wiki/On_the_Number_of_Primes_Less_Than_a_Given_Magnitude)
* [Fungrim - Prime numbers](http://fungrim.org/topic/Prime_numbers/)

### Examples

```
>> PrimePi(100)
25

>> PrimePi(-1)
0

>> PrimePi(3.5)
2

>> PrimePi(E)
1
```

The number of primes up to `n = 1, 2, 3, ...`: [OEIS - A000720](https://oeis.org/A000720)

```
>> PrimePi(Range(24))
{0,1,2,2,3,3,4,4,4,4,5,5,6,6,6,6,7,7,8,8,8,8,9,9}
```

The number of primes below the powers of `10`: [OEIS - A006880](https://oeis.org/A006880)

```
>> Table(PrimePi(10^n), {n, 0, 8})
{0,4,25,168,1229,9592,78498,664579,5761455}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PrimePi](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/PrimePi.java#L19) 
