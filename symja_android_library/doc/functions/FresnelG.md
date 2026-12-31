## FresnelG

```
FresnelG(z)
```

> gives the auxiliary Fresnel function `(1/2 - FresnelC(z)) Cos(Pi z^2/2) + (1/2 - FresnelS(z)) Sin(Pi z^2/2)`.

### Examples

```
>> FresnelG(Infinity)
0

>> FresnelG(1.3)
0.0352552
```

### Related terms 
[FresnelF](FresnelF.md), [FresnelC](FresnelC.md), [FresnelS](FresnelS.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FresnelG](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClassicalSpecialFunctions.java#L484)
