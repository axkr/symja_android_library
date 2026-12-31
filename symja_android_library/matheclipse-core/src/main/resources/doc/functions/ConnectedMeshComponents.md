## ConnectedMeshComponents

```
ConnectedMeshComponents(mesh)
```

> gives the list of the connected components of the mesh region `mesh`.

The cells of a `MeshRegion` belong to one component when they are joined through shared vertices. For a two dimensional `BoundaryMeshRegion` each component is an outer boundary curve together with the holes directly inside it. Each component gets its own renumbered coordinates.

### Examples

```
>> ConnectedMeshComponents(MeshRegion({{0,0},{1,0},{0,1},{5,5},{6,5},{5,6}}, {Polygon({1,2,3}), Polygon({4,5,6})}))
{MeshRegion({{0,0},{1,0},{0,1}},{Polygon({1,2,3})}),MeshRegion({{5,5},{6,5},{5,6}},{Polygon({
1,2,3})})}

>> ConnectedMeshComponents(BoundaryMeshRegion({{0,0},{1,0},{1,1},{0,1},{3,0},{4,0},{4,1}}, {Line({1,2,3,4,1}), Line({5,6,7,5})}))
{BoundaryMeshRegion({{0,0},{1,0},{1,1},{0,1}},Line({1,2,3,4,1})),BoundaryMeshRegion({{
3,0},{4,0},{4,1}},Line({1,2,3,1}))}

>> Length(ConnectedMeshComponents(BoundaryMeshRegion({{0,0},{4,0},{4,4},{0,4},{1,1},{2,1},{2,2},{1,2}}, {Line({1,2,3,4,1}), Line({5,8,7,6,5})})))
1
```

### Related terms 
`MeshRegion`, [BoundaryMeshRegion](BoundaryMeshRegion.md), `ConnectedComponents`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ConnectedMeshComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/GeometricRegionFunctions.java#L2534)
