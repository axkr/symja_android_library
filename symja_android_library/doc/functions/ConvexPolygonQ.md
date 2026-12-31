## ConvexPolygonQ

```
ConvexPolygonQ(poly)
```

> gives `True` if the polygon `poly` with numeric vertices is simple and convex, and `False` otherwise.

All turns along the boundary have the same orientation; vertices on a straight edge are allowed. A polygon in space must lie in a plane. A triangle with symbolic corners gives `True`; anything that is not a polygon gives `False`.

### Examples

```
>> ConvexPolygonQ(Polygon({{0,0},{3,0},{3,2},{0,2}}))
True

>> ConvexPolygonQ(Polygon({{0,0},{3,0},{1,1},{0,3}}))
False

>> ConvexPolygonQ(Polygon({{0,0},{2,0},{0,2},{2,2}}))
False

>> ConvexPolygonQ(Polygon({{0,0,0},{1,0,1},{1,1,1},{0,1,0}}))
True

>> ConvexPolygonQ(Polygon({{0,0},{1,a},{0,1}}))
True
```

### Related terms 
[SimplePolygonQ](SimplePolygonQ.md), [ConvexHullMesh](ConvexHullMesh.md), [Polygon](Polygon.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConvexPolygonQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L2374)
