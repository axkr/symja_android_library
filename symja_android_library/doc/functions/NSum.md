## NSum

```
NSum(expr, {i, imin, imax})
```

> evaluates the numerical approximated sum of `expr` with `i` ranging from `imin` to `imax`.
      
```
NSum(expr, {i, imin, imax, di})
```

> `i` ranges from `imin` to `imax` in steps `di`

See
* [Wikipedia - Series (mathematics)](https://en.wikipedia.org/wiki/Series_(mathematics))
* [Wikipedia - Summation](https://en.wikipedia.org/wiki/Summation)
* [Wikipedia - Convergence_tests](https://en.wikipedia.org/wiki/Convergence_tests)

### Examples

```
>> NSum(k, {k, 1, 10})    
55.0

>> NSum(Sin(k)/k, {k, 1, Infinity})
1.0708

>> NSum(1/Sqrt(k), {k, 1, Infinity})
ComplexInfinity
```

The terms may be known only at the integers. If they decrease at least like a large power of `1/n`, they are added until the rest is negligible:

```
>> NSum(1/Prime(n)!, {n, 1, Infinity})
0.675198

>> NSum(1/2^(2^k), {k, 0, Infinity})
0.816422
```

The terms with a periodic factor like `KroneckerSymbol(k, m)`, `DirichletCharacter(m, j, k)` or `GCD(k, m)` are summed over the periods:

```
>> NSum(GCD(k, 6)/k^3, {k, 1, Infinity})
1.45249
```

A series or a product over the primes of a function of `1/Prime(k)` is calculated with the values of `PrimeZetaP`:

```
>> NSum(1-Cos(2/Prime(k)), {k, 1, Infinity})
0.854658

>> NProduct(Cos(1/Prime(k)), {k, 1, Infinity})
0.792194
```

An alternating or oscillating series whose terms grow at most like a power of `k` has the value of its Abel summation:

```
>> NSum((-1)^k*k, {k, 1, Infinity})
-0.25
```

The option `Method` accepts `Automatic`, `"AlternatingSigns"`, `"EulerMaclaurin"`, `"Integrate"`, `"NIntegrate"` and `"WynnEpsilon"`. The names are checked, the method is always chosen automatically.

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of NSum](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/NSum.java#L33)
