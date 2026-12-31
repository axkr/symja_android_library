## EulerE

```
EulerE(n)
```

> gives the euler number `En`.

```
EulerE(n, x)
```

> gives the Eulerian polynomial.

See
* [Wikipedia - Eulerian polynomials](https://en.wikipedia.org/wiki/Eulerian_number)
* [Wikipedia - Euler number](https://en.wikipedia.org/wiki/Euler_numbers)

### Examples

```
>> EulerE(6)
-61

>> EulerE(10,z)
-155*z+255*z^3-126*z^5+30*z^7-5*z^9+z^10
```

The Euler numbers for `n = 0, 1, 2, ...`: [OEIS - A122045](https://oeis.org/A122045)

```
>> Table(EulerE(n), {n, 0, 16})
{1,0,-1,0,5,0,-61,0,1385,0,-50521,0,2702765,0,-199360981,0,19391512145}
```

The absolute values of the Euler numbers with an even index: [OEIS - A000364](https://oeis.org/A000364)

```
>> Table(Abs(EulerE(2*n)), {n, 0, 9})
{1,1,5,61,1385,50521,2702765,199360981,19391512145,2404879675441}
```

### Github

* [Implementation of EulerE](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L2698) 
