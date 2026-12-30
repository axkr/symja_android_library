## PlotLayout

```
PlotLayout -> "Stacked"
```

> is an option of `Plot`, `ListPlot` and `ListLinePlot` which draws dataset `k` at the sum of datasets `1 ... k`.

```
PlotLayout -> "Percentile"
```

> draws the same sums as percentages of the sum of all datasets.

```
PlotLayout -> "Row"
```

> draws one plot per curve side by side; `"Column"` below each other, `{"Row", n}` in `n` rows and `{"Column", n}` in `n` columns.

`"Overlaid"` (the default of the list plots) and `Automatic` draw all curves in one plot. "Stacked" and "Percentile" apply to the list plots. A curve keeps its color when it gets a plot of its own.

`PlotLayout` has no evaluation of its own.

### Examples

```
>> Cases(ListLinePlot({{1, 2, 3}, {2, 2, 1}}, PlotLayout -> "Stacked"), Line(p_) :> p[[All, 2]], Infinity)
{{1.0,2.0,3.0},{3.0,4.0,4.0}}
```

```
>> Head(Plot({x, x^2, x^3}, {x, 0, 1}, PlotLayout -> {"Column", 2}))
GraphicsGrid
```

### Related terms 
[ListLinePlot](ListLinePlot.md), [Plot](Plot.md), `GraphicsRow`, `GraphicsGrid`
