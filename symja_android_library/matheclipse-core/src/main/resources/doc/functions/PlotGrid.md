## PlotGrid

```
PlotGrid({{g11, g12, ...}, {g21, g22, ...}, ...})
```

> lays out plots in a grid, a narrow gap apart.

The plots of a column share the horizontal range, those of a row the vertical one; each is framed, and only the left column and the bottom row write their tick labels; the inner edges carry ticks without labels.

### Examples

```
>> PlotGrid({{Plot(Sin(x), {x, 0, 2*Pi}), Plot(Cos(x), {x, 0, 2*Pi})}, {Plot(x^2, {x, -2, 2}), Plot(x^3, {x, -2, 2})}})
```

### Related terms 
`GraphicsGrid`, [PlotLayout](PlotLayout.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PlotGrid](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ComposedPlots.java#L566)
