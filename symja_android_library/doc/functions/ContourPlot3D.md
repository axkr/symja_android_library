## ContourPlot3D

```
ContourPlot3D(f, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> draws the surfaces on which `f` has constant values.

```
ContourPlot3D(f == g, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> draws the surface on which the equation holds.

```
ContourPlot3D(f, Element({x, y, z}, region))
```

> draws the surfaces inside the `region`, and the boundary of the region as a translucent hull. The box of the plot is the bounding box of the region. If the region is unbounded, the box is finite: it goes from `-1` to `1` in every direction if there is no bound at all.

A list of functions or equations draws the surfaces of each of them.

Options:
* `Contours` chooses the values of the surfaces, as a number of surfaces or as a list of values.
* `Mesh` cuts the surfaces with planes across each axis, 15 by default. `Mesh -> None` draws no mesh lines, and `Mesh -> {mx, my, mz}` gives each axis its own number or list of positions.
* `RegionFunction` restricts the surfaces to the points for which a function of `x`, `y` and `z` is `True`, in addition to a region.
* `RegionBoundaryStyle` is the style of the hull, `RegionBoundaryStyle -> None` draws no hull.

See
* [Wikipedia - Level set](https://en.wikipedia.org/wiki/Level_set)
* [Wikipedia - Marching cubes](https://en.wikipedia.org/wiki/Marching_cubes)

### Examples

```
>> ContourPlot3D(x^2 + y^2 - z^2 == 1, {x, -2, 2}, {y, -2, 2}, {z, -2, 2})

>> ContourPlot3D(x^2 - y*z, Element({x, y, z}, Ball({0, 0, 0}, 2)))

>> ContourPlot3D(x*y + z, Element({x, y, z}, ImplicitRegion(x + 2*y <= z, {x, y, z})), RegionBoundaryStyle -> Green)
```

### Related terms
[ListContourPlot3D](ListContourPlot3D.md), [SliceContourPlot3D](SliceContourPlot3D.md), [RegionPlot3D](RegionPlot3D.md), [Plot3D](Plot3D.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ContourPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/ContourPlot3D.java#L26)
