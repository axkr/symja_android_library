## GCD

```
GCD(n1, n2, ...)
```

> computes the greatest common divisor of the given integers. 

See
* [Wikipedia - Greatest common divisor](https://en.wikipedia.org/wiki/Greatest_common_divisor) 
* [Fungrim - Greatest common divisor](http://fungrim.org/topic/Greatest_common_divisor/)

### Examples

```
>> GCD(20, 30)
10
>> GCD(10, y)
GCD(10, y)
```

`GCD` is `Listable`:

```
>> GCD(4, {10, 11, 12, 13, 14})
{2, 1, 4, 1, 2}
```

The rows of the triangle of the greatest common divisors of `n` and `k` for `k` from `1` to `n`: [OEIS - A050873](https://oeis.org/A050873)

```
>> Flatten(Table(GCD(n, k), {n, 1, 7}, {k, 1, n}))
{1,1,2,1,1,3,1,2,1,4,1,1,1,1,5,1,2,3,2,1,6,1,1,1,1,1,1,7}
```

### Related terms 
[LCM](LCM.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GCD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L2400) 
