## ReliefPlot

```
ReliefPlot(array)
```

> draws an array of heights as a shaded relief: row `j` is `j` cells up from the bottom, coloured by height and lit from the north west.

`ColorFunction` colours the heights (by default from dark purple for the lowest to light yellow for the highest). `LightingAngle -> {azimuth, elevation}` moves the light, `LightingAngle -> None` leaves out the shading.

### Examples

```
>> ReliefPlot(Table(Sin(i/3)*Cos(j/4) + (i + j)/40, {j, 0, 40}, {i, 0, 50}))
```

```
>> Dimensions(ReliefPlot({{1, 2, 4}, {2, 6, 3}})[[1, 1, 1]])
{2,3,3}
```

### Related terms 
`ListDensityPlot`, `Raster`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ReliefPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/RasterPlots.java#L67)
