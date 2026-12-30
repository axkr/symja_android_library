## DihedralAngle

```
DihedralAngle({p1, p2}, {u, v})
```

> is the dihedral angle along an edge between two half-planes. The edge goes through `p1` and `p2`; from there one half-plane extends in the direction `u`, the other one in the direction `v`.

The angle is the `VectorAngle` of the components of `u` and `v` perpendicular to `p2 - p1`.

### Examples

```
>> DihedralAngle({{0,0,0},{0,0,3}},{{2,0,0},{1,1,5}})
Pi/4

>> DihedralAngle({{1,0,0},{1,2,0}},{{0,0,1},{3,0,-1}})
ArcCos(-1/Sqrt(10))

>> DihedralAngle({{0,0,0},{1,1,1}},{{1,-1,0},{1,0,-1}})
Pi/3
```

### Related terms 
[VectorAngle](VectorAngle.md), `PlanarAngle`, [SolidAngle](SolidAngle.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DihedralAngle](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1037)
