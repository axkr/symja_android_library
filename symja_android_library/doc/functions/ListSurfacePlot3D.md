## ListSurfacePlot3D

```
ListSurfacePlot3D({{p11, p12, ...}, {p21, p22, ...}, ...})
```

> draws the surface through an array of points in space, joining neighbouring points cell by cell.

```
ListSurfacePlot3D({p1, p2, ...})
```

> wraps scattered points `{x, y, z}` in the surface of their convex hull, which is the surface of points taken from a closed convex shape such as a sphere.

`PlotStyle` gives the colour, `ColorFunction` colours by `x, y, z`. Fewer than 3 points give a message; points on a line or in a plane give an empty picture.

### Examples

```
>> ListSurfacePlot3D(Table({Cos(t)*Sin(p), Sin(t)*Sin(p), Cos(p)}, {p, 0, Pi, Pi/8}, {t, 0, 2*Pi, Pi/8}))
```

```
>> Length(First(ListSurfacePlot3D({{0, 0, 0}, {2, 0, 0}, {0, 3, 0}, {0, 0, 1}, {0.1, 0.1, 0.1}}))[[1]])
4
```

### Related terms 
[ListPlot3D](ListPlot3D.md), [ConvexHullMesh](ConvexHullMesh.md), [Graphics3D](Graphics3D.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ListSurfacePlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/ListSurfacePlot3D.java#L30)
