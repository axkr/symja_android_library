## ArcCurvature

```
ArcCurvature({x1(t), x2(t), ...}, t)
```

> gives the curvature of the curve with the real parameter `t`.

```
ArcCurvature(f, t)
```

> gives the curvature of the graph of `f`.

### Examples

```
>> ArcCurvature({Cos(t), Sin(t)}, t)
1

>> ArcCurvature({t, t^2}, t)
2/(1+4*t^2)^(3/2)

>> ArcCurvature({3*Cos(t), 3*Sin(t), 4*t}, t)
3/25
```

### Related terms 
[FrenetSerretSystem](FrenetSerretSystem.md), [ArcLength](ArcLength.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ArcCurvature](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L411)
