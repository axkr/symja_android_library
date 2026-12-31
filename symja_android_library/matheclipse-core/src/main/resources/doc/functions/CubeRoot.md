## CubeRoot

```
CubeRoot(n)
```

> finds the real-valued cube root of the given `n`.

### Examples

```
>> CubeRoot(16)
2*2^(1/3)

>> CubeRoot(-5)
-5^(1/3)

>> CubeRoot(-510000)
-10*510^(1/3)
 
>> CubeRoot(-5.1)
-1.7213006207263157

>> CubeRoot(b)
b^(1/3)   

>> CubeRoot(-0.5)
-0.793701
```

The decimal digits of the cube root of `2`: [OEIS - A002580](https://oeis.org/A002580)

```
>> First(RealDigits(CubeRoot(2), 10, 30))
{1,2,5,9,9,2,1,0,4,9,8,9,4,8,7,3,1,6,4,7,6,7,2,1,0,6,0,7,2,7}
```

### Related terms
[Surd](Surd.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CubeRoot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L1298) 
