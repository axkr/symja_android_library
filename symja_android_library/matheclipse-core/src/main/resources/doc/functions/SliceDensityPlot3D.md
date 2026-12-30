## SliceDensityPlot3D

```
SliceDensityPlot3D(f, surfaces, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> colours the slice `surfaces` through the box by the value of `f`.

The slice surfaces are `"CenterPlanes"` (the three planes through the centre of the box), `"BackPlanes"` (the faces at `xmin`, `ymax` and `zmin`), `"XStackedPlanes"`, `"YStackedPlanes"` and `"ZStackedPlanes"` (3 planes evenly inside the box; `{"ZStackedPlanes", n}` gives `n` planes, `{"ZStackedPlanes", {z1, z2, ...}}` the planes at those positions), an equation in `x`, `y` and `z` (a plane when it is linear in one variable, otherwise a curved surface), `Sphere`, `Ball`, `InfinitePlane`, or a list of these.

`PlotPoints` sets the samples along each side of a plane (default `30`). The rim of the slices is drawn as a line. `ColorFunction` is given `x, y, z, f`; a colour scheme name colours by `f`.

### Examples

```
>> SliceDensityPlot3D(x*y + z, "CenterPlanes", {x, -1, 1}, {y, -1, 1}, {z, -1, 1})
```

```
>> SliceDensityPlot3D(x + y + z, {"ZStackedPlanes", 3}, {x, -1, 1}, {y, -1, 1}, {z, -1, 1}, ColorFunction -> "Rainbow")
```

```
>> SliceDensityPlot3D(x, Sphere({0, 0, 0}, 0.8), {x, -1, 1}, {y, -1, 1}, {z, -1, 1})
```

### Related terms 
[SliceContourPlot3D](SliceContourPlot3D.md), [DensityPlot3D](DensityPlot3D.md), `DensityPlot`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SliceDensityPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/VolumePlots.java#L415)
