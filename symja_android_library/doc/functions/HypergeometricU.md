## HypergeometricU

```
HypergeometricU(a, b, z)
```

> return the Tricomi confluent hypergeometric function `HypergeometricU` fu 

See:
* [Wikipedia - Confluent hypergeometric function](https://en.wikipedia.org/wiki/Confluent_hypergeometric_function)
* [Fungrim - Confluent hypergeometric functions](http://fungrim.org/topic/Confluent_hypergeometric_functions/)

### Examples

```
>> HypergeometricU(1, 4, 8)
41/256

>> HypergeometricU(0, b, z)
1
```

The values `n!*LaguerreL(n, 1)` for `n = 0, 1, 2, ...`: [OEIS - A009940](https://oeis.org/A009940)

```
>> Table((-1)^n*HypergeometricU(-n, 1, 1), {n, 0, 9})
{1,0,-1,-4,-15,-56,-185,-204,6209,112400}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of HypergeometricU](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypergeometricFunctions.java#L3418)
