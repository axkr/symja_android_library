## PrimeOmega

```
PrimeOmega(n)
```

> returns the sum of the exponents of the prime factorization of `n`. 

See
* [Wikipedia - Prime number](https://en.wikipedia.org/wiki/Prime_number)
* [Wikipedia - Integer factorization](https://en.wikipedia.org/wiki/Integer_factorization)

### Examples  

```
>> PrimeOmega(990)
{{2,1},{3,2},{5,1},{11,1}}

>> PrimeOmega(341550071728321)
{{10670053,1},{32010157,1}}

>> PrimeOmega(2010)
{{2, 1}, {3, 1}, {5, 1}, {67, 1}}
```

The number of prime factors of `n = 1, 2, 3, ...`, counted with multiplicity: [OEIS - A001222](https://oeis.org/A001222)

```
>> PrimeOmega(Range(24))
{0,1,1,2,1,2,1,3,2,2,1,3,1,2,2,4,1,3,1,3,2,2,1,4}
```

The semiprimes are the products of two primes: [OEIS - A001358](https://oeis.org/A001358)

```
>> Select(Range(60), PrimeOmega(#) == 2 &)
{4,6,9,10,14,15,21,22,25,26,33,34,35,38,39,46,49,51,55,57,58}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PrimeOmega](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6812) 
