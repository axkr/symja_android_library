## SolidAngle

```
SolidAngle(p, {q1, q2, q3})
```

> is the solid angle at a point `p` spanned by vectors to given points `qi`: the area which this cone cuts out of the unit sphere around `p`.

```
SolidAngle(p, {q1, q2})
```

> gives the plane angle at `p` in two dimensions.

In space the solid angle is `2*ArcTan(d, Abs(Det({a, b, c})))` with the vectors `a, b, c` from `p` and `d = |a| |b| |c| + (a.b) |c| + (a.c) |b| + (b.c) |a|`. Three coplanar vectors span the solid angle `0`.

### Examples

```
>> SolidAngle({0,0,0}, {{3,0,0},{0,2,0},{0,0,7}})
Pi/2

>> SolidAngle({0,0,0}, {{1,0,0},{0,1,0},{1,1,1}})
2*ArcTan(1/(2+Sqrt(3)))

>> N(SolidAngle({0,0,0}, {{1,0,0},{0,1,0},{1,1,1}}))
0.523599

>> SolidAngle({1,1}, {{3,1},{1,4}})
Pi/2
```

### Related terms 
[DihedralAngle](DihedralAngle.md), [VectorAngle](VectorAngle.md), `PlanarAngle`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SolidAngle](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1076)
