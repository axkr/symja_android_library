## AnglePath3D

```
AnglePath3D({{alpha1, beta1, gamma1}, {alpha2, beta2, gamma2}, ...})
```

> gives the points of a path from `{0, 0, 0}` which takes a unit step after each turn.

```
AnglePath3D({{r1, {alpha1, beta1, gamma1}}, ...})
```

> takes steps of length `r_i`.

A frame starts as the identity. Each turn multiplies it by the rotations about the z axis by `alpha`, about the new y axis by `beta` and about the new x axis by `gamma`; then the path steps along the frame's first axis. Exact angles give exact points; their size grows quickly, so a long path needs numerical angles.

### Examples

```
>> AnglePath3D({{Pi/2, 0, 0}, {0, Pi/2, 0}})
{{0,0,0},{0,1,0},{0,1,-1}}

>> Graphics3D(Line(AnglePath3D(Table({Pi/7.0, Pi/9.0, 0}, {40}))))
```

### Related terms
[AnglePath](AnglePath.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AnglePath3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L507)
