## IntegerExponent

```
IntegerExponent(n, b)
```

> gives the highest exponent of `b` that divides `n`.

### Examples

```
>> IntegerExponent(16, 2)
4

>> IntegerExponent(-510000)
4

>> IntegerExponent(10, b)
IntegerExponent(10, b)
```

The exponent of `2` in `n = 1, 2, 3, ...`: [OEIS - A007814](https://oeis.org/A007814)

```
>> Table(IntegerExponent(n, 2), {n, 1, 24})
{0,1,0,2,0,1,0,3,0,1,0,2,0,1,0,4,0,1,0,2,0,1,0,3}
```

The number of zeros at the end of `n!`: [OEIS - A027868](https://oeis.org/A027868)

```
>> Table(IntegerExponent(n!, 10), {n, 0, 30})
{0,0,0,0,0,1,1,1,1,1,2,2,2,2,2,3,3,3,3,3,4,4,4,4,4,6,6,6,6,6,7}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of IntegerExponent](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L1128) 
