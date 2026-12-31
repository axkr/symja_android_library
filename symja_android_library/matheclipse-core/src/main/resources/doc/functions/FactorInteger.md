## FactorInteger

```
FactorInteger(n)
```

> returns the factorization of `n` as a list of factors and exponents. 

```
FactorInteger(n, GaussianIntegers->True)
```

> for gaussian integers you can set the option `GaussianIntegers->True`

```
FactorInteger(n, k)
```

> returns at most `k` factors: the largest prime powers are kept and the smallest are multiplied into one factor. `FactorInteger(n, All)` is the complete factorization.


See 
* [Wikipedia - Integer factorization](https://en.wikipedia.org/wiki/Integer_factorization)
* [Wikipedia - Prime number](https://en.wikipedia.org/wiki/Prime_number)

### Examples  

```
>> FactorInteger(990)
{{2,1},{3,2},{5,1},{11,1}}
 
>> FactorInteger(341550071728321)
{{10670053,1},{32010157,1}}
 
>> factors = FactorInteger(2010)
{{2, 1}, {3, 1}, {5, 1}, {67, 1}}
```

To get back the original number:

```
>> Times @@ Power @@@ factors
2010
```
    
`FactorInteger` factors rational numbers using negative exponents:

```
>> FactorInteger(2010 / 2011)
{{2, 1}, {3, 1}, {5, 1}, {67, 1}, {2011, -1}}
```

At most two factors:

```
>> FactorInteger(831600, 2)
{{11,1},{75600,1}}
```

Gaussian integers:

```
>> FactorInteger(10+30*I, GaussianIntegers->True)
{{-1,1},{1+I,3},{1+I*2,1},{2+I,2}}

>> FactorInteger(11+14*I, GaussianIntegers->True)
{{11+I*14,1}}
```

The greatest prime factor of `n = 1, 2, 3, ...`: [OEIS - A006530](https://oeis.org/A006530)

```
>> Table(FactorInteger(n)[[-1, 1]], {n, 1, 24})
{1,2,3,2,5,3,7,2,3,5,11,3,13,7,5,2,17,3,19,5,7,11,23,3}
```

The different prime factors of `1`, `2`, `3`, ... one after the other: [OEIS - A027748](https://oeis.org/A027748)

```
>> Flatten(Table(FactorInteger(n)[[All, 1]], {n, 1, 20}))
{1,2,3,2,5,2,3,7,2,3,2,5,11,2,3,13,2,7,3,5,2,17,2,3,19,2,5}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FactorInteger](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L3914) 
