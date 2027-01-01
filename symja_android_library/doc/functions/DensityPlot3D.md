## DensityPlot3D

```
DensityPlot3D(f, {x, xmin, xmax}, {y, ymin, ymax}, {z, zmin, zmax})
```

> gives a volume picture of the values of `f` in the box: a `Raster3D` of the values at the points of a grid, scaled into `0 ... 1`, with a colour function which gives each value its colour and opacity.

`PlotPoints -> n` sets the number of cells along each axis (default `15`, at most `30`). `ColorFunction` is given `x, y, z, f`; a colour scheme name colours by `f`. `OpacityFunction` is a number for every cell, or a function of the value scaled to `0 ... 1` (of the value itself with `OpacityFunctionScaling -> False`). By default the values are counted into 20 bins: the most frequent ones, as many as hold 80% of the values, are nearly clear (opacity 0.01) and the rest half opaque, so what stands out from the bulk of the volume shows.

### Examples

```
>> DensityPlot3D(Exp(-(x^2 + y^2 + z^2)), {x, -2, 2}, {y, -2, 2}, {z, -2, 2})
```

```
>> Dimensions(Cases(DensityPlot3D(x - y + z, {x, 0, 2}, {y, 0, 2}, {z, 0, 2}, PlotPoints -> 3), Raster3D(a_, ___) :> a, Infinity)[[1]])
{3,3,3}
```

### Related terms 
[Raster3D](Raster3D.md), [SliceDensityPlot3D](SliceDensityPlot3D.md), `DensityPlot`, [ContourPlot3D](ContourPlot3D.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DensityPlot3D](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics3d/VolumePlots.java#L198)
