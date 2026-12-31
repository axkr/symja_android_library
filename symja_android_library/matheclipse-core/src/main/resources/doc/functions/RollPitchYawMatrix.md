## RollPitchYawMatrix

```
RollPitchYawMatrix({a, b, c})
```

> gives the rotation matrix `R(1, c) . R(2, b) . R(3, a)`, the rotation by `a` about the z axis, then by `b` about the y axis and by `c` about the x axis.

```
RollPitchYawMatrix({a, b, c}, {i, j, k})
```

> gives `R(k, c) . R(j, b) . R(i, a)` with the rotations `R` about the coordinate axes `i, j, k`.

### Examples

```
>> RollPitchYawMatrix({0, Pi/2, 0})
{{0,0,1},
 {0,1,0},
 {-1,0,0}}

>> RollPitchYawMatrix({Pi/3, 0, 0})
{{1/2,-Sqrt(3)/2,0},
 {Sqrt(3)/2,1/2,0},
 {0,0,1}}

>> RollPitchYawMatrix({0, 0, Pi/2}, {1, 2, 3})
{{0,-1,0},
 {1,0,0},
 {0,0,1}}
```

### Related terms 
[RotationMatrix](RotationMatrix.md), `EulerMatrix`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RollPitchYawMatrix](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/MatrixConstructionFunctions.java#L421)
