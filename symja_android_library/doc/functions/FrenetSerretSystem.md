## FrenetSerretSystem

```
FrenetSerretSystem({x(t), y(t)}, t)
```

> gives `{{k}, {T, N}}`: the signed curvature, the unit tangent and the unit normal of a plane curve.

```
FrenetSerretSystem({x(t), y(t), z(t)}, t)
```

> gives `{{k, tau}, {T, N, B}}`: the curvature, the torsion and the tangent, normal and binormal vectors of a space curve.

### Examples

```
>> FrenetSerretSystem({Cos(t), Sin(t)}, t)
{{1},{{-Sin(t),Cos(t)},{-Cos(t),-Sin(t)}}}
```

### Related terms 
[ArcCurvature](ArcCurvature.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FrenetSerretSystem](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L441)
