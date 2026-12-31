## StreamDensityPlot

```
StreamDensityPlot({vx, vy}, {x, xmin, xmax}, {y, ymin, ymax})
```

> draws the streamlines of the vector field over a density plot of its speed.

```
StreamDensityPlot({{vx, vy}, s}, {x, xmin, xmax}, {y, ymin, ymax})
```

> shows the scalar field `s` underneath instead.

`ColorFunction`, `ColorFunctionScaling`, `PlotPoints` and `PlotLegends` go to the density, `StreamPoints`, `StreamStyle`, `StreamScale` and `StreamColorFunction` to the streamlines. By default the density runs from blue where the speed is low to red where it is high (`"ThermometerColors"`), and the lines are drawn in dark gray.

### Examples

```
>> StreamDensityPlot({-y, x}, {x, -2, 2}, {y, -2, 2})
```

```
>> StreamDensityPlot({{y, -x}, x*y}, {x, -2, 2}, {y, -2, 2}, ColorFunction -> "Rainbow")
```

### Related terms 
`StreamPlot`, `DensityPlot`, `VectorPlot`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StreamDensityPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L87)
