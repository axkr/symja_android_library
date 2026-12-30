## JuliaSetPlot

```
JuliaSetPlot(c)
```

> draws the filled Julia set of `z -> z^2 + c` in black, with the points outside coloured by how fast their orbits escape.

```
JuliaSetPlot(f, z)
```

> draws it for the polynomial `f` of degree 1 or more in `z`.

The framed picture spans the filled set with a small margin; a set without area is framed by the points which escape slowest, and a polynomial of degree 1 by the square around its escape radius. `PlotPoints` sets the samples along the longer side (default 140), `MaxIterations` how long an orbit is followed (default 100), `ColorFunction` colours the scaled escape time (by default light blue for a fast escape through purple and orange to yellow).

### Examples

```
>> JuliaSetPlot(-0.8 + 0.156*I)
```

```
>> JuliaSetPlot(z^3 + 0.4, z)
```

```
>> JuliaSetPlot(Sin(z), z)
JuliaSetPlot(Sin(z),z)
```

### Related terms 
[MandelbrotSetIterationCount](MandelbrotSetIterationCount.md), `Raster`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of JuliaSetPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/RasterPlots.java#L238)
