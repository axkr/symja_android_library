## ListContourPlot3D

```
ListContourPlot3D(array)
```

> draws the surfaces on which the values of a three-dimensional `array` have constant values.

```
ListContourPlot3D({{x1, y1, z1, f1}, {x2, y2, z2, f2}, ...})
```

> does the same for the values `f` at the points `{x, y, z}`.

The value `array[[i, j, k]]` belongs to the point `x = k - 1`, `y = j - 1`, `z = i - 1`; the option `DataRange -> {{x0, x1}, {y0, y1}, {z0, z1}}` spreads the values over another box.

The points may be given in any order. If they fill a grid, whose distances may differ, the values are read as an array over it. Between other points the function is taken as linear on the tetrahedra of their Delaunay triangulation. Rows which are not four finite numbers are left out.

The option `Contours` chooses the values of the surfaces.

See
* [Wikipedia - Marching cubes](https://en.wikipedia.org/wiki/Marching_cubes)

### Examples

```
>> ListContourPlot3D(Table(x^2 + y^2 + z^2, {z, -2, 2}, {y, -2, 2}, {x, -2, 2}), Contours -> {2})

>> ListContourPlot3D(Flatten(Table({x, y, z, x*y - z}, {x, -1, 1, 0.25}, {y, -1, 1, 0.25}, {z, -1, 1, 0.25}), 2))

>> Head(ListContourPlot3D(Table(x^2 + y^2 + z^2, {z, -2, 2}, {y, -2, 2}, {x, -2, 2}), Contours -> {2}))
```

### Related terms
[ContourPlot3D](ContourPlot3D.md), [ListSurfacePlot3D](ListSurfacePlot3D.md), `ListDensityPlot3D`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of ListContourPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/ListContourPlot3D.java#L37)
