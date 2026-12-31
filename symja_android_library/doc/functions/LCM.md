## LCM

```
LCM(n1, n2, ...)
```

> computes the least common multiple of the given integers.

See
* [Wikipedia - Least common multiple](https://en.wikipedia.org/wiki/Least_common_multiple) 

### Examples

```
>> LCM(15, 20)
60
>> LCM(20, 30, 40, 50)
600
```

The least common multiple of the numbers from `1` to `n`: [OEIS - A003418](https://oeis.org/A003418)

```
>> Table(Apply(LCM, Range(n)), {n, 1, 20})
{1,2,6,12,60,60,420,840,2520,2520,27720,27720,360360,360360,360360,720720,
12252240,12252240,232792560,232792560}
```

### Related terms 
[GCD](GCD.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LCM](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L3300) 
