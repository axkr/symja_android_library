## SliceContourPlot3D

```
SliceContourPlot3D(f, surfaces, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> draws the contour bands of `f` on the slice `surfaces` through the box, with the contour lines between them.

The slice surfaces are `"CenterPlanes"` (the three planes through the centre of the box), `"BackPlanes"` (the faces at `xmin`, `ymax` and `zmin`), `"XStackedPlanes"`, `"YStackedPlanes"` and `"ZStackedPlanes"` (3 planes evenly inside the box; `{"ZStackedPlanes", n}` gives `n` planes, `{"ZStackedPlanes", {z1, z2, ...}}` the planes at those positions), an equation in `x`, `y` and `z` (a plane when it is linear in one variable, otherwise a curved surface), `Sphere`, `Ball`, `InfinitePlane`, or a list of these.

`Contours -> n` gives `n` evenly spaced levels, `Contours -> {c1, c2, ...}` those levels; by default about ten round values. `ContourStyle` styles the contour lines, `ContourStyle -> None` leaves them out. A band is coloured by the value in its middle. Each level gets one contour line, and the rim of the slices is drawn as a line too.

### Examples

```
>> SliceContourPlot3D(x^2 + y^2 + z^2, "CenterPlanes", {x, -1, 1}, {y, -1, 1}, {z, -1, 1})
```

```
>> Length(Cases(SliceContourPlot3D(x, z == 0, {x, 0, 1}, {y, 0, 1}, {z, -1, 1}, Contours -> {0.25, 0.5, 0.75}), _Polygon, Infinity))
4
```

### Related terms 
[SliceDensityPlot3D](SliceDensityPlot3D.md), `ContourPlot`, `ContourPlot3D`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SliceContourPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/VolumePlots.java#L449)
