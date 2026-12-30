## Below

```
Placed(expr, Below)
```

> is a position for `Placed`: `expr` is put below the object, for example a legend below a plot.

`Below` has no evaluation of its own.

### Examples

```
>> Plot(Sin(x), {x, 0, 6}, PlotLegends -> Placed("Expressions", Below))[[2]]
Placed(LineLegend({RGBColor(0.24,0.6,0.8)},{Sin(x)}),Below)
```

### Related terms
`Above`, [After](After.md), `Before`, `Placed`, `PlotLegends`
