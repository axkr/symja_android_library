## PrimePowerQ

```
PrimePowerQ(n)
```

> returns `True` if `n` is a power of a prime number.

### Examples

```
>> PrimePowerQ(9)
True

>> PrimePowerQ(52142)
False

>> PrimePowerQ(-8)
True

>> PrimePowerQ(371293)
True

>> PrimePowerQ(1)
False
```

The powers of a prime with a positive exponent: [OEIS - A246655](https://oeis.org/A246655)

```
>> Select(Range(64), PrimePowerQ)
{2,3,4,5,7,8,9,11,13,16,17,19,23,25,27,29,31,32,37,41,43,47,49,53,59,61,64}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PrimePowerQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L6967) 
