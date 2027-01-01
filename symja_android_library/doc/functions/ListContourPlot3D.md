## ListContourPlot3D

```
ListContourPlot3D(array)
```

> draws the surfaces on which the values of a three-dimensional `array` have constant values.

The value `array[[i, j, k]]` belongs to the point `x = k - 1`, `y = j - 1`, `z = i - 1`; the option `DataRange -> {{x0, x1}, {y0, y1}, {z0, z1}}` spreads the values over another box. The option `Contours` chooses the values of the surfaces.

See
* [Wikipedia - Marching cubes](https://en.wikipedia.org/wiki/Marching_cubes)

### Examples

```
>> ListContourPlot3D(Table(x^2 + y^2 + z^2, {z, -2, 2}, {y, -2, 2}, {x, -2, 2}), Contours -> {2})

>> Head(ListContourPlot3D(Table(x^2 + y^2 + z^2, {z, -2, 2}, {y, -2, 2}, {x, -2, 2}), Contours -> {2}))
```

### Related terms
[ContourPlot3D](ContourPlot3D.md), [ListSurfacePlot3D](ListSurfacePlot3D.md), `ListDensityPlot3D`

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of ListContourPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/ListContourPlot3D.java#L28)
