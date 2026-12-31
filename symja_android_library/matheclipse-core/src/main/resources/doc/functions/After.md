## After

```
Placed(expr, After)
```

> is a position for `Placed`: `expr` is put after the object, for example a legend to the right of a plot.

`After` has no evaluation of its own.

### Examples

```
>> Plot(Sin(x), {x, 0, 6}, PlotLegends -> Placed("Expressions", After))[[2]]
Placed(LineLegend({RGBColor(0.24,0.6,0.8)},{Sin(x)}),After)
```

### Related terms
`Before`, [Below](Below.md), `Above`, `Placed`, `PlotLegends`
