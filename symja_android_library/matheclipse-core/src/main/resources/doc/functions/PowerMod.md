## PowerMod

```
PowerMod(x, y, m)
```

> computes `x^y` modulo `m`. `x` and `m` must be Gaussian integers and the `y` must be an integer or rational number.

See
* [Wikipedia - Exponentiation](https://en.wikipedia.org/wiki/Modular_exponentiation)

### Examples

```
>> PowerMod(2, 10000000, 3)
1
>> PowerMod(3, -2, 10)
9
```

0 is not invertible modulo 2.

```
>> PowerMod(0, -1, 2)
PowerMod(0, -1, 2)
```

The third argument of `PowerMod` should be nonzero.

```
>> PowerMod(5, 2, 0)
 PowerMod(5, 2, 0)
```

`PowerMod` works on square roots.

```
>> PowerMod(3,1/2,2)
1
```

`PowerMod` works on Gaussian integers.

```
>> PowerMod(2+I,2,19)
3+I*4
```

The powers of `2` modulo `11`: [OEIS - A036117](https://oeis.org/A036117)

```
>> Table(PowerMod(2, n, 11), {n, 0, 20})
{1,2,4,8,5,10,9,7,3,6,1,2,4,8,5,10,9,7,3,6,1}
```

The odd composite numbers which pass Fermat's primality test for the base `2`: [OEIS - A001567](https://oeis.org/A001567)

```
>> Select(Range(3, 2000, 2), CompositeQ(#) && PowerMod(2, # - 1, #) == 1 &)
{341,561,645,1105,1387,1729,1905}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PowerMod](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L2270) 
