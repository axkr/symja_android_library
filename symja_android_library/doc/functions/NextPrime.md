## NextPrime

```
NextPrime(n)
```

> gives the next prime after `n`.
	
```
NextPrime(n, k)
```

> gives the `k`th  prime after `n`.

The negatives of the primes count: the primes are ordered `..., -5, -3, -2, 2, 3, 5, ...`. A negative `k` counts downwards; a real `n` starts from `Floor(n)` going up and from `Ceiling(n)` going down. `NextPrime(n, 0)` is `n` if `n` or `-n` is a prime.

### Examples

```
>> NextPrime(10000)
10007
>> NextPrime(100, -5)
73
>> NextPrime(10, -5)
-2
>> NextPrime(100, 5)
113
>> NextPrime(5.5, 100)
563
>> NextPrime(5, 10.5)
NextPrime(5, 10.5)

>> NextPrime(-10)
-7
```

The smallest prime greater than `n = 0, 1, 2, ...`: [OEIS - A151800](https://oeis.org/A151800)

```
>> Table(NextPrime(n), {n, 0, 20})
{2,2,3,5,5,7,7,11,11,11,11,13,13,17,17,17,17,19,19,23,23}
```

The distances from `2^n` to the next prime: [OEIS - A013597](https://oeis.org/A013597)

```
>> Table(NextPrime(2^n) - 2^n, {n, 1, 20})
{1,1,3,1,5,3,3,1,9,7,5,3,17,27,3,1,29,3,21,7}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NextPrime](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6328) 
