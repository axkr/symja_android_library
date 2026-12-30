## SimplePolygonQ

```
SimplePolygonQ(poly)
```

> gives `True` if the boundary of the polygon `poly` with numeric vertices does not touch or cross itself, and `False` otherwise.

A simple polygon has no repeated vertex, no two edges that are not neighbours meet, and no edge folds back on the previous one.

### Examples

```
>> SimplePolygonQ(Polygon({{0,0},{4,0},{4,3},{2,1},{0,3}}))
True

>> SimplePolygonQ(Polygon({{0,0},{2,2},{2,0},{0,2}}))
False

>> SimplePolygonQ(Polygon({{0,0},{2,0},{2,2},{1,0},{0,2}}))
False

>> SimplePolygonQ(Polygon({{0,0},{1,0},{2,0}}))
False

>> SimplePolygonQ(Polygon({{0,0},{1,0},{1,1},{0,1}},{{1,2,3,4}}))
True
```

### Related terms 
[ConvexPolygonQ](ConvexPolygonQ.md), [Polygon](Polygon.md), [TriangulateMesh](TriangulateMesh.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SimplePolygonQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L2374)
