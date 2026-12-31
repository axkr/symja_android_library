## BitOr

```
BitOr(int1, int2, int3, ...)
```

> returns the bitwise `OR` of the integer numbers `int1, int2, int3, ...`.
 
### Examples

```
>> Table(BitOr(n,3), {n,-10,10})
{-9,-9,-5,-5,-5,-5,-1,-1,-1,-1,3,3,3,3,7,7,7,7,11,11,11}
```

The bitwise or of `n` and `2*n` for `n = 0, 1, 2, ...`: [OEIS - A163617](https://oeis.org/A163617)

```
>> Table(BitOr(n, 2*n), {n, 0, 20})
{0,3,6,7,12,15,14,15,24,27,30,31,28,31,30,31,48,51,54,55,60}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BitOr](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerFunctions.java#L373) 
