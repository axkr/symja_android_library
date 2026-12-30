## CircumscribedBall

```
CircumscribedBall({p1, p2, ...})
```

> gives the `Ball` of minimal radius that contains the points.

```
CircumscribedBall(reg)
```

> gives the minimal ball around the vertices of a `Point`, `Line`, `Polygon`, `Triangle`, `Simplex` or `Tetrahedron`.

The ball is the smallest ball through at most `n + 1` of the points that contains all of them, found with Welzl's algorithm. Exact points give an exact center and radius.

### Examples

```
>> CircumscribedBall({{0,0},{6,0},{0,8}})
Ball({3,4},5)

>> CircumscribedBall({{0,0},{10,0},{5,1}})
Ball({5,0},5)

>> CircumscribedBall({{0,0,0},{2,0,0},{0,2,0},{0,0,2}})
Ball({2/3,2/3,2/3},2*Sqrt(2/3))

>> CircumscribedBall(Polygon({{0,0},{4,0},{4,2},{0,2}}))
Ball({2,1},Sqrt(5))

>> CircumscribedBall({{0.,0.},{3.,0.},{0.,4.}})
Ball({1.5,2.0},2.5)

>> CircumscribedBall(Tuples(Range(0,7),2))
Ball({7/2,7/2},7/Sqrt(2))
```

### Related terms 
`Ball`, [BoundingRegion](BoundingRegion.md), [RegionCentroid](RegionCentroid.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CircumscribedBall](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L1126)
