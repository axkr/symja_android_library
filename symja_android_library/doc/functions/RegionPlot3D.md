## RegionPlot3D

```
RegionPlot3D(pred, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> draws the solid where the condition `pred` holds, as its surface.

```
RegionPlot3D(pred, Element({x, y, z}, region))
```

> uses the bounding box of `region` as the three ranges.

```
RegionPlot3D(region)
```

> draws a region of space like `Sphere()` or `ImplicitRegion(x^2 + y^2 < z && z < 1, {x, y, z})`.

```
RegionPlot3D({region1, region2, ...})
```

> draws several regions, each in its own colour.

`pred` is made of comparisons like `x*y*z < 1`, `And`, `Or` and `Not`, or any other expression which is `True` or `False` at a point of space. A point where the condition cannot be decided, such as `Sqrt(x) < 1` at a negative `x`, is not in the solid; in `x < 0 || Sqrt(x) < 1` it is, because the other part holds. Where the solid meets the plot box, its surface is closed by a flat cap. The edges of these caps are drawn in the `BoundaryStyle`, black by default.

By default the surface has mesh lines across the `x`, `y` and `z` axis: `Mesh -> n` draws `n` of them for each axis and `Mesh -> None` none. `MeshFunctions` draws the levels of other functions of `x, y, z`, and `MeshShading` paints the patches between the lines. A patch with the shade `Automatic` keeps the colour of the surface, also the colours of a `ColorFunction`. A plot of a region has no mesh lines and no axes unless `Axes -> True` is given; a region which isn't a primitive of `Graphics3D` must have bounds which `RegionBounds` can find.

`ScalingFunctions -> {sx, sy, sz}` scales the axes. Each entry is `None`, `"Log"`, `"SignedLog"` (a logarithm to both sides of zero), `"Reverse"` or a pair `{f, g}` of a monotonic function and its inverse. An end of a range where the scaling is infinite, like the one of a logarithm at `0`, moves inwards by a small part of the range. A range which begins where the scaling has no value, like the negative numbers for a logarithm, is cut there, and an axis without any value is not scaled.

`PlotTheme -> "Monochrome"` draws grey surfaces, `PlotTheme -> "Business"` blue ones with mesh lines only across the `z` axis. `NormalsFunction -> f` gives the curved surface the normals `f(x, y, z)`, and `NormalsFunction -> None` shows its flat faces.

`PlotStyle`, `Lighting`, `PlotPoints` and the other `Graphics3D` options are supported.

### Examples

```
>> RegionPlot3D(x^2 + y^2 + z^2 < 1, {x, -1, 1}, {y, -1, 1}, {z, -1, 1})

>> RegionPlot3D(x*y*z < 1, {x, -5, 5}, {y, -5, 5}, {z, -5, 5}, PlotStyle -> Directive(Cyan, "Roughness" -> 0.0), Mesh -> None)
```

```
>> RegionPlot3D(x < 0 || Sqrt(x) < 1/2, {x, -1, 1}, {y, -1, 1}, {z, -1, 1})

>> RegionPlot3D(Sphere())

>> RegionPlot3D(RegionDifference(Ball(), Cuboid()), PlotStyle -> Cyan)

>> RegionPlot3D(x + y*z < 1, {x, -2, 2}, {y, -2, 2}, {z, -2, 2}, Mesh -> 5, MeshFunctions -> {Norm({#1, #2, #3}) &}, MeshShading -> {Yellow, Blue})

>> RegionPlot3D(1 < x^2 + y^2 - z^2 < 2, {x, -2, 2}, {y, -2, 2}, {z, -1, 1}, PlotTheme -> "Monochrome")

>> RegionPlot3D(4*x^2 + y^2 < z^2, {x, -8, 8}, {y, -8, 8}, {z, -8, 8}, ScalingFunctions -> {None, None, "SignedLog"})
```

### Related terms
[ContourPlot3D](ContourPlot3D.md), [Plot3D](Plot3D.md), [Graphics3D](Graphics3D.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of RegionPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/RegionPlot3D.java#L33)
