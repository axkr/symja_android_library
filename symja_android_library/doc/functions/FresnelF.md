## FresnelF

```
FresnelF(z)
```

> gives the auxiliary Fresnel function `(1/2 - FresnelS(z)) Cos(Pi z^2/2) - (1/2 - FresnelC(z)) Sin(Pi z^2/2)`.

### Examples

```
>> FresnelF(0)
1/2

>> FresnelF(1.3)
0.229507
```

### Related terms 
[FresnelG](FresnelG.md), [FresnelC](FresnelC.md), [FresnelS](FresnelS.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FresnelF](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L484)
