## Hypergeometric1F1

```
Hypergeometric1F1(a, b, z)
```

> return the `Hypergeometric1F1` function

See:
* [Wikipedia - Confluent hypergeometric function](https://en.wikipedia.org/wiki/Confluent_hypergeometric_function)
* [Wikipedia - Generalized hypergeometric function](https://en.wikipedia.org/wiki/Generalized_hypergeometric_function)
* [Fungrim - Confluent hypergeometric functions](http://fungrim.org/topic/Confluent_hypergeometric_functions/)

### Examples

```
>> Hypergeometric1F1(1, 2, 0.5)
1.29744

>> Hypergeometric1F1(1, 2, x)
(-1+E^x)/x
```

For a negative integer `a` the series ends, and the result is a polynomial:

```
>> Hypergeometric1F1(-2, 1, x)
1-2*x+x^2/2
```

`Hypergeometric1F1(1, b, z)` with a half-integer `b` and a real number `z` is written with `Erf` or `Erfi`:

```
>> Hypergeometric1F1(1, 7/2, 4)
-55/64+15/256*E^4*Sqrt(Pi)*Erf(2)
```

The number of ways to place any number of rooks which don't attack each other on a board of `n` rows and `n` columns, for `n = 0, 1, 2, ...`: [OEIS - A002720](https://oeis.org/A002720)

```
>> Table(n!*Hypergeometric1F1(-n, 1, -1), {n, 0, 10})
{1,2,7,34,209,1546,13327,130922,1441729,17572114,234662231}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Hypergeometric1F1](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L1428)
