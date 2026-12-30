## TriangulateMesh

```
TriangulateMesh(reg)
```

> gives a `MeshRegion` of triangles that covers the simple polygon, the two dimensional boundary mesh region with one boundary curve, or the polygons of the two dimensional mesh region `reg`.

```
TriangulateMesh(reg, MaxCellMeasure -> a)
```

> splits every triangle into four until no triangle has an area greater than `a`.

The triangles come from ear clipping and are counterclockwise. `MaxCellMeasure -> {"Length" -> l}` bounds the edge length instead of the area. A boundary mesh with holes is not triangulated.

### Examples

```
>> TriangulateMesh(Polygon({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}}))
MeshRegion({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}},{Polygon({{6,1,2},{2,3,4},{2,4,
5},{2,5,6}})})

>> RegionMeasure(TriangulateMesh(Polygon({{0,0},{3,0},{3,3},{2,3},{2,1},{0,1}})))
5

>> TriangulateMesh(Polygon({{0,0},{2,0},{2,2},{0,2}}), MaxCellMeasure -> 1)
MeshRegion({{0,0},{2,0},{2,2},{0,2},{0,1},{1,0},{1,1},{2,1},{1,2}},{Polygon({{4,
5,7},{5,1,6},{7,6,2},{5,6,7},{2,8,7},{8,3,9},{7,9,4},{8,9,7}})})

>> MeshCellCount(TriangulateMesh(Polygon({{0,0},{2,0},{2,2},{0,2}}), MaxCellMeasure -> 0.1), 2)
128
```

### Related terms 
`DelaunayMesh`, `MeshRegion`, `DiscretizeRegion`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TriangulateMesh](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L2712)
